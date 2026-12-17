package com.it3180hust.service;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.it3180hust.exception.UserException;
import com.it3180hust.model.User;
import com.it3180hust.request.AddressRequest;
import com.it3180hust.request.UpdateUserProfileRequest;
import com.it3180hust.response.UserProfileResponse;


public interface UserService {
    public User findUserById(Long userId) throws UserException;

    public User findUserProfileByJwt(String jwt) throws UserException;

    public UserProfileResponse getUserProfile(String jwt) throws UserException;

    public UserProfileResponse updateUserProfile(String jwt, UpdateUserProfileRequest request) throws UserException;

    public UserProfileResponse.AddressSummary addUserAddress(String jwt, AddressRequest request) throws UserException;

    public UserProfileResponse.AddressSummary updateUserAddress(String jwt, Long addressId, AddressRequest request) throws UserException;

    public void deleteUserAddress(String jwt, Long addressId) throws UserException;

    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException;

}
