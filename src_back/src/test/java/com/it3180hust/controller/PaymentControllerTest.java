package com.it3180hust.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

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
