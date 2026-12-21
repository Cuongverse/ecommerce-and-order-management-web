package com.it3180hust.service;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;

import com.it3180hust.config.VNPayConfig;
import com.it3180hust.model.Order;

@Service
public class PaymentServiceImplementation implements PaymentService {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final OrderService orderService;
    private final VNPayConfig vnPayConfig;

    public PaymentServiceImplementation(OrderService orderService, VNPayConfig vnPayConfig) {
        this.orderService = orderService;
        this.vnPayConfig = vnPayConfig;
    }

    @Override
    public String createPaymentUrl(Long orderId, String ipAddress, String returnUrl) throws Exception {

        Order order = orderService.findOrderById(orderId);

        String status = order.getOrderStatus();
        if (!"PENDING".equalsIgnoreCase(status)
                && !"PLACED".equalsIgnoreCase(status)
                && !"CREATED".equalsIgnoreCase(status)) {
            throw new Exception("Order is not pending");
        }

        long payableVnd = (order.getTotalDiscountedPrice() != null && order.getTotalDiscountedPrice() > 0)
                ? order.getTotalDiscountedPrice()
                : Math.round(order.getTotalPrice());
        long amount = payableVnd * 100L;

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

        ZonedDateTime nowVn = ZonedDateTime.now(VIETNAM_ZONE);
        String createDate = nowVn.format(formatter);
        String expireDate = nowVn.plusMinutes(15).format(formatter);

        String normalizedIp = (ipAddress == null || ipAddress.isBlank()
                || "0:0:0:0:0:0:0:1".equals(ipAddress) || "::1".equals(ipAddress))
                ? "127.0.0.1"
                : ipAddress;

        String effectiveReturnUrl = resolveReturnUrl(returnUrl);
        String txnRef = order.getId() + "_" + System.currentTimeMillis();

        Map<String, String> params = new TreeMap<>();

        params.put("vnp_Version", VNPayConfig.VNPAY_VERSION);
        params.put("vnp_Command", VNPayConfig.VNPAY_COMMAND);
        params.put("vnp_TmnCode", vnPayConfig.getTmnCode());
        params.put("vnp_Amount", String.valueOf(amount));
        params.put("vnp_CurrCode", VNPayConfig.VNPAY_CURRENCY);
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_OrderInfo", "Thanh toan don hang " + order.getId());
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", VNPayConfig.VNPAY_LOCALE);
        params.put("vnp_ReturnUrl", effectiveReturnUrl);
        params.put("vnp_IpAddr", normalizedIp);
        params.put("vnp_CreateDate", createDate);
        params.put("vnp_ExpireDate", expireDate);

        StringBuilder hashData = new StringBuilder();
        StringBuilder query = new StringBuilder();

        for (Map.Entry<String, String> entry : params.entrySet()) {

            String encodedKey = URLEncoder.encode(
                    entry.getKey(), StandardCharsets.UTF_8);

            String encodedValue = URLEncoder.encode(
                    entry.getValue(), StandardCharsets.UTF_8);

            if (hashData.length() > 0) {
                hashData.append("&");
                query.append("&");
            }

            hashData.append(encodedKey).append("=").append(encodedValue);
            query.append(encodedKey).append("=").append(encodedValue);
        }

        Mac hmac = Mac.getInstance("HmacSHA512");

        SecretKeySpec secretKey = new SecretKeySpec(
                vnPayConfig.getHashSecret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA512"
        );

        hmac.init(secretKey);

        byte[] hash = hmac.doFinal(
                hashData.toString().getBytes(StandardCharsets.UTF_8));

        StringBuilder secureHash = new StringBuilder();

        for (byte b : hash) {
            secureHash.append(String.format("%02x", b));
        }

        query.append("&vnp_SecureHash=").append(secureHash);

        return vnPayConfig.getVnpayUrl() + "?" + query;
    }

    private String resolveReturnUrl(String candidate) {
        if (candidate != null && !candidate.isBlank()) {
            String trimmed = candidate.trim();
            try {
                URI uri = URI.create(trimmed);
                String scheme = uri.getScheme();
                if (("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                        && uri.getHost() != null) {
                    return trimmed;
                }
            } catch (IllegalArgumentException ignored) {
                // Fall back to configured return URL
            }
        }
        return vnPayConfig.getReturnUrl();
    }
}
