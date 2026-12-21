package com.it3180hust.controller;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.it3180hust.config.VNPayConfig;
import com.it3180hust.exception.OrderException;
import com.it3180hust.model.Order;
import com.it3180hust.model.User;
import com.it3180hust.service.OrderService;
import com.it3180hust.service.PaymentService;
import com.it3180hust.service.UserService;

@RestController
@RequestMapping("/api/payment")
public class PaymentController {

    private final PaymentService paymentService;
    private final OrderService orderService;
    private final UserService userService;
    private final VNPayConfig vnPayConfig;

    public PaymentController(PaymentService paymentService,
                             OrderService orderService,
                             UserService userService,
                             VNPayConfig vnPayConfig) {
        this.paymentService = paymentService;
        this.orderService = orderService;
        this.userService = userService;
        this.vnPayConfig = vnPayConfig;
    }

    @GetMapping("/create-payment-url")
    public String createPaymentUrl(@RequestParam Long orderId,
                                   @RequestParam(required = false) String returnUrl,
                                   HttpServletRequest request,
                                   @RequestHeader("Authorization") String jwt)
                                   throws Exception {
        User user = userService.findUserProfileByJwt(jwt);
        Order order = orderService.findOrderById(orderId);

        boolean isAdmin = "ROLE_ADMIN".equals(user.getRole());
        if (!isAdmin && (order.getUser() == null || !order.getUser().getId().equals(user.getId()))) {
            throw new AccessDeniedException("You do not have permission to pay for this order.");
        }

        String ipAddress = request.getRemoteAddr();
        String forwardedFor = request.getHeader("X-Forwarded-For");

        if (forwardedFor != null && !forwardedFor.isBlank()) {
            ipAddress = forwardedFor.split(",")[0].trim();
        }

        return paymentService.createPaymentUrl(orderId, ipAddress, returnUrl);
    }

    @PostMapping("/simulate-success")
    public ResponseEntity<Order> simulatePaymentSuccess(
            @RequestParam Long orderId,
            @RequestHeader("Authorization") String jwt) throws Exception {
        User user = userService.findUserProfileByJwt(jwt);
        Order order = orderService.findOrderById(orderId);

        boolean isAdmin = "ROLE_ADMIN".equals(user.getRole());
        if (!isAdmin && (order.getUser() == null || !order.getUser().getId().equals(user.getId()))) {
            throw new AccessDeniedException("You do not have permission to pay for this order.");
        }

        String simulatedTxnNo = "TEST-SIM-" + System.currentTimeMillis();
        Order paidOrder = orderService.completeVnpayPayment(orderId, simulatedTxnNo);
        return new ResponseEntity<>(paidOrder, HttpStatus.OK);
    }

    /**
     * Verifies VNPay return parameters forwarded by the frontend payment-result page
     * and idempotently marks the order as paid & confirmed when valid.
     */
    @GetMapping("/vnpay-verify")
    public ResponseEntity<Map<String, Object>> vnpayVerify(@RequestParam Map<String, String> params) {
        Map<String, Object> body = new LinkedHashMap<>();
        String rawTxnRef = params.get("vnp_TxnRef");
        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        String transactionNo = params.get("vnp_TransactionNo");
        String bankCode = params.get("vnp_BankCode");
        String payDate = params.get("vnp_PayDate");

        Long parsedOrderId = tryParseOrderId(rawTxnRef);
        if (parsedOrderId != null) {
            body.put("orderId", parsedOrderId);
        }
        if (responseCode != null) body.put("responseCode", responseCode);
        if (transactionNo != null) body.put("transactionNo", transactionNo);
        if (bankCode != null) body.put("bankCode", bankCode);
        if (payDate != null) body.put("payDate", payDate);

        try {
            if (!verifySignature(params)) {
                body.put("status", "failed");
                body.put("verified", false);
                body.put("message", "Invalid VNPay signature. Payment could not be verified.");
                return ResponseEntity.ok(body);
            }
            body.put("verified", true);

            if (parsedOrderId == null) {
                body.put("status", "failed");
                body.put("message", "Invalid order reference returned from VNPay.");
                return ResponseEntity.ok(body);
            }

            long vnpAmount = Long.parseLong(params.getOrDefault("vnp_Amount", "-1"));
            body.put("amount", vnpAmount > 0 ? vnpAmount / 100L : 0L);

            Order order = orderService.findOrderById(parsedOrderId);
            long expectedAmount = expectedAmountFor(order);
            if (vnpAmount != expectedAmount) {
                body.put("status", "failed");
                body.put("message", "Payment amount does not match Order #" + parsedOrderId + ".");
                return ResponseEntity.ok(body);
            }

            if (!"00".equals(responseCode) || (transactionStatus != null && !"00".equals(transactionStatus))) {
                body.put("status", "failed");
                body.put("orderStatus", order.getOrderStatus());
                body.put("paymentStatus", order.getPaymentDetails() != null ? order.getPaymentDetails().getStatus() : "PENDING");
                body.put("message", describeVnpayFailure(responseCode));
                return ResponseEntity.ok(body);
            }

            if (!isAlreadyPaidByVnpay(order)) {
                String currentStatus = order.getOrderStatus();
                if (!"PENDING".equalsIgnoreCase(currentStatus)
                        && !"PLACED".equalsIgnoreCase(currentStatus)
                        && !"CREATED".equalsIgnoreCase(currentStatus)) {
                    body.put("status", "failed");
                    body.put("orderStatus", currentStatus);
                    body.put("message", "Order #" + parsedOrderId + " is in status " + currentStatus + " and cannot accept payment.");
                    return ResponseEntity.ok(body);
                }
                order = orderService.completeVnpayPayment(parsedOrderId, transactionNo);
            }

            body.put("status", "success");
            body.put("orderStatus", order.getOrderStatus());
            body.put("paymentStatus", order.getPaymentDetails() != null ? order.getPaymentDetails().getStatus() : "COMPLETED");
            body.put("message", "Thank you! Your VNPay payment has been verified and Order #" + parsedOrderId + " is now confirmed.");
            return ResponseEntity.ok(body);
        } catch (NumberFormatException | OrderException ex) {
            body.put("status", "failed");
            body.put("verified", false);
            body.put("message", "Could not match payment to a valid order.");
            return ResponseEntity.ok(body);
        } catch (Exception ex) {
            body.put("status", "failed");
            body.put("verified", false);
            body.put("message", "An unexpected error occurred while verifying payment.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
        }
    }

    @GetMapping("/vnpay-callback")
    public ResponseEntity<Void> vnpayCallback(@RequestParam Map<String, String> params)
            throws Exception {

        Long parsedOrderId = tryParseOrderId(params.get("vnp_TxnRef"));
        String orderIdStr = parsedOrderId != null ? String.valueOf(parsedOrderId) : params.get("vnp_TxnRef");

        if (!verifySignature(params)) {
            return redirectToResult("failed", null, "Invalid signature");
        }
        if (!"00".equals(params.get("vnp_ResponseCode"))
                || !"00".equals(params.get("vnp_TransactionStatus"))) {
            return redirectToResult("failed", orderIdStr, describeVnpayFailure(params.get("vnp_ResponseCode")));
        }

        Long orderId;
        long vnpAmount;
        Order order;
        try {
            orderId = parseOrderId(params.get("vnp_TxnRef"));
            vnpAmount = Long.parseLong(params.get("vnp_Amount"));
            order = orderService.findOrderById(orderId);
        } catch (NumberFormatException | OrderException ex) {
            return redirectToResult("failed", orderIdStr, "Invalid order or amount");
        }

        long expectedAmount = expectedAmountFor(order);
        if (vnpAmount != expectedAmount) {
            return redirectToResult("failed", String.valueOf(orderId), "Invalid order or amount");
        }

        // If IPN already confirmed this VNPay payment before the browser redirect arrived, treat as success
        if (isAlreadyPaidByVnpay(order)) {
            return redirectToResult("success", String.valueOf(orderId), "Payment successful");
        }

        if (!"PENDING".equalsIgnoreCase(order.getOrderStatus())
                && !"PLACED".equalsIgnoreCase(order.getOrderStatus())
                && !"CREATED".equalsIgnoreCase(order.getOrderStatus())) {
            return redirectToResult("failed", String.valueOf(orderId), "Invalid order or amount");
        }

        orderService.completeVnpayPayment(orderId, params.get("vnp_TransactionNo"));
        return redirectToResult("success", String.valueOf(orderId), "Payment successful");
    }

    @GetMapping("/vnpay-ipn")
    public ResponseEntity<Map<String, String>> vnpayIpn(@RequestParam Map<String, String> params) {
        try {
            if (!verifySignature(params)) {
                return ipnResponse("97", "Invalid Checksum");
            }

            Long orderId;
            Order order;
            try {
                orderId = parseOrderId(params.get("vnp_TxnRef"));
                order = orderService.findOrderById(orderId);
            } catch (NumberFormatException | OrderException ex) {
                return ipnResponse("01", "Order not Found");
            }

            long vnpAmount;
            try {
                vnpAmount = Long.parseLong(params.get("vnp_Amount"));
            } catch (NumberFormatException ex) {
                return ipnResponse("04", "Invalid Amount");
            }

            long expectedAmount = expectedAmountFor(order);
            if (vnpAmount != expectedAmount) {
                return ipnResponse("04", "Invalid Amount");
            }

            if (!"PENDING".equalsIgnoreCase(order.getOrderStatus())
                    && !"PLACED".equalsIgnoreCase(order.getOrderStatus())
                    && !"CREATED".equalsIgnoreCase(order.getOrderStatus())) {
                return ipnResponse("02", "Order already confirmed");
            }

            if ("00".equals(params.get("vnp_ResponseCode"))
                    && "00".equals(params.get("vnp_TransactionStatus"))) {
                orderService.completeVnpayPayment(orderId, params.get("vnp_TransactionNo"));
            }

            return ipnResponse("00", "Confirm Success");
        } catch (Exception ex) {
            return ipnResponse("99", "Unknown error");
        }
    }

    private Long parseOrderId(String txnRef) {
        if (txnRef == null || txnRef.isBlank()) {
            throw new NumberFormatException("Empty vnp_TxnRef");
        }
        String trimmed = txnRef.trim();
        int sep = trimmed.indexOf('_');
        String idPart = sep > 0 ? trimmed.substring(0, sep) : trimmed;
        return Long.parseLong(idPart);
    }

    private Long tryParseOrderId(String txnRef) {
        try {
            return parseOrderId(txnRef);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private long expectedAmountFor(Order order) {
        long payableVnd = (order.getTotalDiscountedPrice() != null && order.getTotalDiscountedPrice() > 0)
                ? order.getTotalDiscountedPrice()
                : Math.round(order.getTotalPrice());
        return payableVnd * 100L;
    }

    private String describeVnpayFailure(String code) {
        if (code == null) return "Payment was not completed.";
        return switch (code) {
            case "24" -> "Payment was cancelled by the customer.";
            case "11" -> "Payment session expired before completion.";
            case "12" -> "Card or bank account is locked.";
            case "13" -> "Incorrect OTP entered.";
            case "51" -> "Insufficient account balance to complete payment.";
            case "65" -> "Daily transaction limit exceeded on your account.";
            case "75" -> "Payment bank is temporarily under maintenance.";
            default -> "Payment failed (VNPay code: " + code + ").";
        };
    }

    private boolean verifySignature(Map<String, String> params) throws Exception {
        String secureHash = params.get("vnp_SecureHash");
        String tmnCode = params.get("vnp_TmnCode");
        if (secureHash == null || tmnCode == null
                || !vnPayConfig.getTmnCode().trim().equalsIgnoreCase(tmnCode.trim())) {
            return false;
        }

        Map<String, String> fields = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            if (key != null && key.startsWith("vnp_")
                    && !"vnp_SecureHash".equals(key)
                    && !"vnp_SecureHashType".equals(key)) {
                fields.put(key, entry.getValue());
            }
        }

        StringBuilder hashData = new StringBuilder();
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            if (entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            if (hashData.length() > 0) {
                hashData.append("&");
            }
            hashData.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
            hashData.append("=");
            hashData.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }

        Mac hmac = Mac.getInstance("HmacSHA512");
        SecretKeySpec secretKey = new SecretKeySpec(
                vnPayConfig.getHashSecret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA512"
        );
        hmac.init(secretKey);

        byte[] hash = hmac.doFinal(hashData.toString().getBytes(StandardCharsets.UTF_8));
        StringBuilder calculatedHash = new StringBuilder();
        for (byte b : hash) {
            calculatedHash.append(String.format("%02x", b));
        }

        return MessageDigest.isEqual(
                calculatedHash.toString().getBytes(StandardCharsets.UTF_8),
                secureHash.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    private boolean isAlreadyPaidByVnpay(Order order) {
        return order.getPaymentDetails() != null
                && "VNPAY".equalsIgnoreCase(order.getPaymentDetails().getPaymentMethod())
                && "COMPLETED".equalsIgnoreCase(order.getPaymentDetails().getStatus());
    }

    private ResponseEntity<Map<String, String>> ipnResponse(String rspCode, String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("RspCode", rspCode);
        body.put("Message", message);
        return ResponseEntity.ok(body);
    }

    private ResponseEntity<Void> redirectToResult(String status, String orderId, String message) {
        String base = vnPayConfig.getPaymentResultUrl();
        String sep = base.contains("?") ? "&" : "?";
        String target = base + sep + "status="
                + URLEncoder.encode(status, StandardCharsets.UTF_8)
                + (orderId != null ? "&orderId=" + URLEncoder.encode(orderId, StandardCharsets.UTF_8) : "")
                + "&message=" + URLEncoder.encode(message, StandardCharsets.UTF_8);

        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(target))
                .build();
    }
}
