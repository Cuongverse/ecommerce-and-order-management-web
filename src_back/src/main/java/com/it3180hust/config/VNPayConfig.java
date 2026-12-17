package com.it3180hust.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class VNPayConfig {

    public static final String VNPAY_VERSION = "2.1.0";
    public static final String VNPAY_COMMAND = "pay";
    public static final String VNPAY_CURRENCY = "VND";
    public static final String VNPAY_LOCALE = "vn";

    @Value("${vnpay.url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}")
    private String vnpayUrl;

    @Value("${vnpay.tmn-code:YOUR_TMN_CODE}")
    private String tmnCode;

    @Value("${vnpay.hash-secret:YOUR_HASH_SECRET}")
    private String hashSecret;

    @Value("${vnpay.return-url:http://localhost:5432/api/payment/vnpay-callback}")
    private String returnUrl;

    @Value("${app.frontend.payment-result-url:http://127.0.0.1:5500/src_front/payment-result.html}")
    private String paymentResultUrl;

    public String getVnpayUrl() {
        return vnpayUrl;
    }

    public String getTmnCode() {
        return tmnCode;
    }

    public String getHashSecret() {
        return hashSecret;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public String getPaymentResultUrl() {
        return paymentResultUrl;
    }
}