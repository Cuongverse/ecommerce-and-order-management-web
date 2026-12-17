package com.it3180hust.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
import com.it3180hust.model.Address;
import com.it3180hust.model.User;
import com.it3180hust.repository.AddressRepository;
import com.it3180hust.repository.UserRepository;
import com.it3180hust.request.AddressRequest;
import com.it3180hust.request.UpdateUserProfileRequest;
import com.it3180hust.response.UserProfileResponse;

@SpringBootTest
@Transactional
class UserProfileControllerTest {

    @Autowired
    private UserController userController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private JwtProvider jwtProvider;

    @Test
    void getUserProfileReturnsCompleteSafeProfile() throws Exception {
        User user = createTestUser("profile-get@example.com", "Nguyen", "An", "0912345678", "ROLE_USER");
        Address address = new Address();
        address.setFirstName("Nguyen");
        address.setLastName("An");
        address.setStreetAddress("1 Dai Co Viet");
        address.setCity("Hanoi");
        address.setProvince("Hanoi");
        address.setZipCode("100000");
        address.setMobile("0912345678");
        address.setUser(user);
        addressRepository.save(address);
        user.getAddress().add(address);
        userRepository.saveAndFlush(user);

        String bearer = bearerTokenFor(user);

        ResponseEntity<UserProfileResponse> response = userController.getUserProfileHandler(bearer);
        assertEquals(HttpStatus.OK, response.getStatusCode());

        UserProfileResponse body = response.getBody();
        assertNotNull(body);
        assertEquals(user.getId(), body.getId());
        assertEquals("Nguyen An", body.getName());
        assertEquals("Nguyen", body.getFirstName());
        assertEquals("An", body.getLastName());
        assertEquals("profile-get@example.com", body.getEmail());
        assertEquals("0912345678", body.getMobile());
        assertEquals("ROLE_USER", body.getRole());
        assertNotNull(body.getCreatedAt());
        assertEquals(1, body.getAddresses().size());
        assertEquals("1 Dai Co Viet", body.getAddresses().get(0).getStreetAddress());
        assertNull(body.getJwt());
    }

    @Test
    void updateUserProfileUpdatesDetailsAndRefreshesJwtWhenEmailChanges() throws Exception {
        User user = createTestUser("profile-old@example.com", "Old", "Name", "0900000000", "ROLE_USER");
        String bearer = bearerTokenFor(user);

        UpdateUserProfileRequest req = new UpdateUserProfileRequest(
                "Minh",
                "Tran",
                "profile-new@example.com",
                "0987654321"
        );

        ResponseEntity<UserProfileResponse> updateResponse = userController.updateUserProfileHandler(bearer, req);
        assertEquals(HttpStatus.OK, updateResponse.getStatusCode());

        UserProfileResponse updated = updateResponse.getBody();
        assertNotNull(updated);
        assertEquals("Minh Tran", updated.getName());
        assertEquals("Minh", updated.getFirstName());
        assertEquals("Tran", updated.getLastName());
        assertEquals("profile-new@example.com", updated.getEmail());
        assertEquals("0987654321", updated.getMobile());
        assertEquals("ROLE_USER", updated.getRole());
        assertNotNull(updated.getJwt());

        ResponseEntity<UserProfileResponse> followUp = userController.getUserProfileHandler("Bearer " + updated.getJwt());
        assertEquals(HttpStatus.OK, followUp.getStatusCode());
        assertEquals("Minh Tran", followUp.getBody().getName());
        assertEquals("profile-new@example.com", followUp.getBody().getEmail());
    }

    @Test
    void updateUserProfileRejectsDuplicateEmail() {
        User userA = createTestUser("user-a@example.com", "User", "A", "0911111111", "ROLE_USER");
        createTestUser("user-b@example.com", "User", "B", "0922222222", "ROLE_USER");

        UpdateUserProfileRequest req = new UpdateUserProfileRequest(
                "User",
                "A",
                "user-b@example.com",
                "0911111111"
        );

        assertThrows(IllegalArgumentException.class,
                () -> userController.updateUserProfileHandler(bearerTokenFor(userA), req));
    }

    @Test
    void addUpdateAndDeleteShippingAddressWorksForOwnerAndBlocksOthers() throws Exception {
        User owner = createTestUser("addr-owner@example.com", "Owner", "User", "0912345678", "ROLE_USER");
        User intruder = createTestUser("addr-other@example.com", "Other", "User", "0999999999", "ROLE_USER");
        String ownerJwt = bearerTokenFor(owner);
        String intruderJwt = bearerTokenFor(intruder);

        AddressRequest createReq = new AddressRequest(
                "Owner", "User", "123 Le Thanh Nghi", "Hanoi", "Hanoi", "100000", "0912345678"
        );
        ResponseEntity<UserProfileResponse.AddressSummary> createdRes =
                userController.addUserAddressHandler(ownerJwt, createReq);
        assertEquals(HttpStatus.CREATED, createdRes.getStatusCode());
        assertNotNull(createdRes.getBody());
        Long addressId = createdRes.getBody().getId();
        assertNotNull(addressId);
        assertEquals("123 Le Thanh Nghi", createdRes.getBody().getStreetAddress());

        AddressRequest updateReq = new AddressRequest(
                "Owner", "Updated", "456 Tran Dai Nghia", "Hanoi", "Hanoi", "100001", "0988888888"
        );
        assertThrows(AccessDeniedException.class,
                () -> userController.updateUserAddressHandler(intruderJwt, addressId, updateReq));

        ResponseEntity<UserProfileResponse.AddressSummary> updatedRes =
                userController.updateUserAddressHandler(ownerJwt, addressId, updateReq);
        assertEquals(HttpStatus.OK, updatedRes.getStatusCode());
        assertEquals("456 Tran Dai Nghia", updatedRes.getBody().getStreetAddress());
        assertEquals("0988888888", updatedRes.getBody().getMobile());

        assertThrows(AccessDeniedException.class,
                () -> userController.deleteUserAddressHandler(intruderJwt, addressId));

        userController.deleteUserAddressHandler(ownerJwt, addressId);
        ResponseEntity<UserProfileResponse> profileAfterDelete = userController.getUserProfileHandler(ownerJwt);
        assertEquals(0, profileAfterDelete.getBody().getAddresses().size());
    }

    private User createTestUser(String email, String firstName, String lastName, String mobile, String role) {
        User user = new User();
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setMobile(mobile);
        user.setRole(role);
        user.setPassword("encoded-password");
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
