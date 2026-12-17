package com.it3180hust.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.it3180hust.exception.UserException;
import com.it3180hust.request.AddressRequest;
import com.it3180hust.request.UpdateUserProfileRequest;
import com.it3180hust.response.ApiResponse;
import com.it3180hust.response.UserProfileResponse;
import com.it3180hust.service.UserService;

import jakarta.validation.Valid;

@RestController 
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService){
        this.userService = userService;
    }

    @GetMapping("/profile")
    public ResponseEntity<UserProfileResponse> getUserProfileHandler(
            @RequestHeader("Authorization") String jwt) throws UserException{
        UserProfileResponse profile = userService.getUserProfile(jwt);

        return new ResponseEntity<>(profile, HttpStatus.OK);
    }

    @PutMapping("/profile")
    public ResponseEntity<UserProfileResponse> updateUserProfileHandler(
            @RequestHeader("Authorization") String jwt,
            @Valid @RequestBody UpdateUserProfileRequest request) throws UserException{
        UserProfileResponse updated = userService.updateUserProfile(jwt, request);

        return new ResponseEntity<>(updated, HttpStatus.OK);
    }

    @PostMapping("/addresses")
    public ResponseEntity<UserProfileResponse.AddressSummary> addUserAddressHandler(
            @RequestHeader("Authorization") String jwt,
            @Valid @RequestBody AddressRequest request) throws UserException{
        UserProfileResponse.AddressSummary created = userService.addUserAddress(jwt, request);

        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @PutMapping("/addresses/{addressId}")
    public ResponseEntity<UserProfileResponse.AddressSummary> updateUserAddressHandler(
            @RequestHeader("Authorization") String jwt,
            @PathVariable Long addressId,
            @Valid @RequestBody AddressRequest request) throws UserException{
        UserProfileResponse.AddressSummary updated = userService.updateUserAddress(jwt, addressId, request);

        return new ResponseEntity<>(updated, HttpStatus.OK);
    }

    @DeleteMapping("/addresses/{addressId}")
    public ResponseEntity<ApiResponse> deleteUserAddressHandler(
            @RequestHeader("Authorization") String jwt,
            @PathVariable Long addressId) throws UserException{
        userService.deleteUserAddress(jwt, addressId);

        ApiResponse res = new ApiResponse();
        res.setMessage("Shipping address removed successfully.");
        res.setStatus(true);
        return new ResponseEntity<>(res, HttpStatus.OK);
    }
}
