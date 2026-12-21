package com.it3180hust.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import com.it3180hust.config.JwtProvider;
import com.it3180hust.config.VNPayConfig;
import com.it3180hust.model.Order;
import com.it3180hust.model.User;
import com.it3180hust.repository.OrderRepository;
import com.it3180hust.repository.UserRepository;

@SpringBootTest
@Transactional
class PaymentControllerTest {

    @Autowired
    private PaymentController paymentController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private VNPayConfig vnPayConfig;

    @Test
    void simulatePaymentSuccessMarksPendingOrderAsPaidAndConfirmed() throws Exception {
        User owner = createUser("sim-owner@example.com", "ROLE_USER");
        User other = createUser("sim-other@example.com", "ROLE_USER");

        Order order = new Order();
        order.setUser(owner);
        order.setOrderStatus("PENDING");
        order.setTotalPrice(500000);
        order.setTotalDiscountedPrice(450000);
        order.setOrderDate(LocalDateTime.now());
        order.setCreatedAt(LocalDateTime.now());
        order = orderRepository.saveAndFlush(order);

        Long orderId = order.getId();
        assertThrows(AccessDeniedException.class,
                () -> paymentController.simulatePaymentSuccess(orderId, bearerTokenFor(other)));

        ResponseEntity<Order> response = paymentController.simulatePaymentSuccess(orderId, bearerTokenFor(owner));
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("CONFIRMED", response.getBody().getOrderStatus());
        assertEquals("COMPLETED", response.getBody().getPaymentDetails().getStatus());
        assertEquals("VNPAY", response.getBody().getPaymentDetails().getPaymentMethod());
        assertTrue(response.getBody().getPaymentDetails().getPaymentId().startsWith("TEST-SIM-"));
    }

    @Test
    void vnpayIpnHandlesValidationConfirmationAndIdempotentCallback() throws Exception {
        User owner = createUser("ipn-owner@example.com", "ROLE_USER");

        Order order = new Order();
        order.setUser(owner);
        order.setOrderStatus("PENDING");
        order.setTotalPrice(200000);
        order.setTotalDiscountedPrice(200000);
        order.setOrderDate(LocalDateTime.now());
        order.setCreatedAt(LocalDateTime.now());
        order = orderRepository.saveAndFlush(order);

        // 1) Invalid checksum -> 97
        Map<String, String> badHashParams = signedVnpayParams(order.getId(), 20000000L, "00", "00", "TXN001");
        badHashParams.put("vnp_SecureHash", "deadbeef");
        ResponseEntity<Map<String, String>> badHashRes = paymentController.vnpayIpn(badHashParams);
        assertEquals("97", badHashRes.getBody().get("RspCode"));

        // 2) Order not found -> 01
        Map<String, String> notFoundParams = signedVnpayParams(999999999L, 20000000L, "00", "00", "TXN002");
        ResponseEntity<Map<String, String>> notFoundRes = paymentController.vnpayIpn(notFoundParams);
        assertEquals("01", notFoundRes.getBody().get("RspCode"));

        // 3) Invalid amount -> 04
        Map<String, String> wrongAmountParams = signedVnpayParams(order.getId(), 10000000L, "00", "00", "TXN003");
        ResponseEntity<Map<String, String>> wrongAmountRes = paymentController.vnpayIpn(wrongAmountParams);
        assertEquals("04", wrongAmountRes.getBody().get("RspCode"));

        // 4) Valid IPN -> 00 and order confirmed
        Map<String, String> validParams = signedVnpayParams(order.getId(), 20000000L, "00", "00", "TXN004");
        ResponseEntity<Map<String, String>> okRes = paymentController.vnpayIpn(validParams);
        assertEquals("00", okRes.getBody().get("RspCode"));

        Order updated = orderRepository.findById(order.getId()).orElseThrow();
        assertEquals("CONFIRMED", updated.getOrderStatus());
        assertEquals("COMPLETED", updated.getPaymentDetails().getStatus());
        assertEquals("TXN004", updated.getPaymentDetails().getPaymentId());

        // 5) Duplicate IPN -> 02 (Order already confirmed)
        ResponseEntity<Map<String, String>> duplicateRes = paymentController.vnpayIpn(validParams);
        assertEquals("02", duplicateRes.getBody().get("RspCode"));

        // 6) Browser Return URL callback arriving after IPN -> still redirects to success
        ResponseEntity<Void> callbackRes = paymentController.vnpayCallback(validParams);
        assertEquals(HttpStatus.FOUND, callbackRes.getStatusCode());
        assertNotNull(callbackRes.getHeaders().getLocation());
        assertTrue(callbackRes.getHeaders().getLocation().toString().contains("status=success"));
    }

    @Test
    void vnpayVerifyConfirmsPendingOrderSupportsTimestampedTxnRefAndIsIdempotent() throws Exception {
        User owner = createUser("verify-owner@example.com", "ROLE_USER");

        Order order = new Order();
        order.setUser(owner);
        order.setOrderStatus("PENDING");
        order.setTotalPrice(300000);
        order.setTotalDiscountedPrice(285000);
        order.setOrderDate(LocalDateTime.now());
        order.setCreatedAt(LocalDateTime.now());
        order = orderRepository.saveAndFlush(order);

        String txnRefWithAttempt = order.getId() + "_1734793200123";
        Map<String, String> signed = signedVnpayParamsWithTxnRef(
                txnRefWithAttempt, 28500000L, "00", "00", "VNP998877");
        signed.put("vnp_BankCode", "NCB");
        // Re-sign including vnp_BankCode, then append a non-vnp query param to ensure verifySignature ignores it
        signed = resignVnpayFields(signed);
        signed.put("extraClientParam", "ignored");

        ResponseEntity<Map<String, Object>> res = paymentController.vnpayVerify(signed);
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertNotNull(res.getBody());
        assertEquals("success", res.getBody().get("status"));
        assertEquals(true, res.getBody().get("verified"));
        assertEquals(order.getId(), res.getBody().get("orderId"));
        assertEquals("CONFIRMED", res.getBody().get("orderStatus"));
        assertEquals("COMPLETED", res.getBody().get("paymentStatus"));
        assertEquals(285000L, res.getBody().get("amount"));

        Order reloaded = orderRepository.findById(order.getId()).orElseThrow();
        assertEquals("CONFIRMED", reloaded.getOrderStatus());
        assertEquals("COMPLETED", reloaded.getPaymentDetails().getStatus());
        assertEquals("VNP998877", reloaded.getPaymentDetails().getPaymentId());

        // Refreshing payment-result.html calls vnpayVerify again and stays idempotent
        ResponseEntity<Map<String, Object>> repeatRes = paymentController.vnpayVerify(signed);
        assertEquals("success", repeatRes.getBody().get("status"));
        assertEquals("CONFIRMED", repeatRes.getBody().get("orderStatus"));

        // Tampered hash is rejected
        Map<String, String> tampered = new TreeMap<>(signed);
        tampered.put("vnp_SecureHash", "0000deadbeef");
        ResponseEntity<Map<String, Object>> badRes = paymentController.vnpayVerify(tampered);
        assertEquals("failed", badRes.getBody().get("status"));
        assertEquals(false, badRes.getBody().get("verified"));
    }

    private Map<String, String> signedVnpayParams(Long orderId, long amount, String responseCode,
            String transactionStatus, String transactionNo) throws Exception {
        return signedVnpayParamsWithTxnRef(String.valueOf(orderId), amount, responseCode, transactionStatus, transactionNo);
    }

    private Map<String, String> signedVnpayParamsWithTxnRef(String txnRef, long amount, String responseCode,
            String transactionStatus, String transactionNo) throws Exception {
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_TmnCode", vnPayConfig.getTmnCode());
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_Amount", String.valueOf(amount));
        params.put("vnp_ResponseCode", responseCode);
        params.put("vnp_TransactionStatus", transactionStatus);
        params.put("vnp_TransactionNo", transactionNo);
        return resignVnpayFields(params);
    }

    private Map<String, String> resignVnpayFields(Map<String, String> rawParams) throws Exception {
        Map<String, String> params = new TreeMap<>(rawParams);
        params.remove("vnp_SecureHash");
        params.remove("vnp_SecureHashType");

        StringBuilder hashData = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (!entry.getKey().startsWith("vnp_")) continue;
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
        StringBuilder secureHash = new StringBuilder();
        for (byte b : hash) {
            secureHash.append(String.format("%02x", b));
        }

        params.put("vnp_SecureHash", secureHash.toString());
        return params;
    }

    private User createUser(String email, String role) {
        User user = new User();
        user.setEmail(email);
        user.setFirstName("Test");
        user.setLastName("User");
        user.setRole(role);
        user.setPassword("encoded");
        user.setCreatedAt(LocalDateTime.now());
        return userRepository.saveAndFlush(user);
    }

    private String bearerTokenFor(User user) {
        var auth = new UsernamePasswordAuthenticationToken(
                user.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority(user.getRole()))
        );
        return "Bearer " + jwtProvider.generateToken(auth);
    }
}
