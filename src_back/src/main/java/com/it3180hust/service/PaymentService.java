package com.it3180hust.service;

public interface PaymentService {

    default String createPaymentUrl(Long orderId, String ipAddress) throws Exception {
        return createPaymentUrl(orderId, ipAddress, null);
    }

    String createPaymentUrl(Long orderId, String ipAddress, String returnUrl) throws Exception;

}
