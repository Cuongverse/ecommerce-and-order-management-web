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
                                   HttpServletRequest request,
                                    @RequestHeader("Authorization") String jwt) 
                                    throws Exception {
        User user = userService.findUserProfileByJwt(jwt);
        Order order = orderService.findOrderById(orderId);

        if (order.getUser() == null || !order.getUser().getId().equals(user.getId())){
            throw new AccessDeniedException("You do not have permission to pay for this order.");
        } 
        
        String ipAddress = request.getRemoteAddr();
        String forwardedFor = request.getHeader("X-Forwarded-For");

        if (forwardedFor != null && !forwardedFor.isBlank()) {
            ipAddress = forwardedFor.split(",")[0].trim();
        }

        return paymentService.createPaymentUrl(orderId, ipAddress);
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

    @GetMapping("/vnpay-callback")
    public ResponseEntity<Void> vnpayCallback(@RequestParam Map<String, String> params)
            throws Exception {

        if (!verifySignature(params)) {
            return redirectToResult("failed", null, "Invalid signature");
        }
        if (!"00".equals(params.get("vnp_ResponseCode"))
                || !"00".equals(params.get("vnp_TransactionStatus"))) {
            return redirectToResult("failed", params.get("vnp_TxnRef"), "Payment failed");
        }

        Long orderId;
        long vnpAmount;
        Order order;
        try {
            orderId = Long.parseLong(params.get("vnp_TxnRef"));
            vnpAmount = Long.parseLong(params.get("vnp_Amount"));
            order = orderService.findOrderById(orderId);
        } catch (NumberFormatException | OrderException ex) {
            return redirectToResult("failed", params.get("vnp_TxnRef"), "Invalid order or amount");
        }

        long expectedAmount = (long) order.getTotalDiscountedPrice() * 100;
        if (vnpAmount != expectedAmount) {
            return redirectToResult("failed", String.valueOf(orderId), "Invalid order or amount");
        }

        // If IPN already confirmed this VNPay payment before the browser redirect arrived, treat as success
        if (isAlreadyPaidByVnpay(order)) {
            return redirectToResult("success", String.valueOf(orderId), "Payment successful");
        }

        if (!"PENDING".equalsIgnoreCase(order.getOrderStatus())) {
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
                orderId = Long.parseLong(params.get("vnp_TxnRef"));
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

            long expectedAmount = (long) order.getTotalDiscountedPrice() * 100;
            if (vnpAmount != expectedAmount) {
                return ipnResponse("04", "Invalid Amount");
            }

            if (!"PENDING".equalsIgnoreCase(order.getOrderStatus())) {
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

    private boolean verifySignature(Map<String, String> params) throws Exception {
        String secureHash = params.get("vnp_SecureHash");
        if (secureHash == null || !vnPayConfig.getTmnCode().equals(params.get("vnp_TmnCode"))) {
            return false;
        }

        Map<String, String> fields = new TreeMap<>(params);
        fields.remove("vnp_SecureHash");
        fields.remove("vnp_SecureHashType");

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