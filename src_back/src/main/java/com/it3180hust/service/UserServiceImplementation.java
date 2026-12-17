package com.it3180hust.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.it3180hust.config.JwtProvider;
import com.it3180hust.exception.UserException;
import com.it3180hust.model.Address;
import com.it3180hust.model.User;
import com.it3180hust.repository.AddressRepository;
import com.it3180hust.repository.UserRepository;
import com.it3180hust.request.AddressRequest;
import com.it3180hust.request.UpdateUserProfileRequest;
import com.it3180hust.response.UserProfileResponse;

@Service 
public class UserServiceImplementation implements UserService{

    private final JwtProvider jwtProvider;
    private final UserRepository userRepository;
    private final AddressRepository addressRepository;

    public UserServiceImplementation(UserRepository userRepository,
                                     AddressRepository addressRepository,
                                     JwtProvider jwtProvider){
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.jwtProvider = jwtProvider;
    }

    @Override
    public User findUserById(Long userId) throws UserException {
        Optional<User> user = userRepository.findById(userId);

        if (user.isPresent()){
            return user.get();
        }
        throw new UserException("User Not Found With ID - " + userId);
    }

    @Override
    public User findUserProfileByJwt(String jwt) throws UserException {
        String email = jwtProvider.getEmailFromToken(jwt);

        User user = userRepository.findByEmail(email);

        if (user == null){
            throw new UserException("User Not Found With Email " + email);
        }
        return user;
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getUserProfile(String jwt) throws UserException {
        User user = findUserProfileByJwt(jwt);
        if (user.getAddress() != null) {
            user.getAddress().size();
        }
        return UserProfileResponse.fromUser(user, null);
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserProfile(String jwt, UpdateUserProfileRequest request) throws UserException {
        User user = findUserProfileByJwt(jwt);

        String nextFirstName = request.getFirstName().trim();
        String nextLastName = request.getLastName().trim();
        String nextEmail = request.getEmail().trim().toLowerCase();
        String nextMobile = request.getMobile() != null ? request.getMobile().trim() : "";

        boolean emailChanged = !nextEmail.equalsIgnoreCase(user.getEmail());
        if (emailChanged) {
            User existingWithEmail = userRepository.findByEmail(nextEmail);
            if (existingWithEmail != null && !existingWithEmail.getId().equals(user.getId())) {
                throw new IllegalArgumentException("Email is already in use by another account.");
            }
            user.setEmail(nextEmail);
        }

        user.setFirstName(nextFirstName);
        user.setLastName(nextLastName);
        user.setMobile(nextMobile.isEmpty() ? null : nextMobile);

        User saved = userRepository.save(user);
        if (saved.getAddress() != null) {
            saved.getAddress().size();
        }

        String refreshedJwt = null;
        if (emailChanged) {
            List<GrantedAuthority> authorities = new ArrayList<>();
            if (saved.getRole() != null && !saved.getRole().isEmpty()) {
                authorities.add(new SimpleGrantedAuthority(saved.getRole()));
            }
            Authentication auth = new UsernamePasswordAuthenticationToken(saved.getEmail(), null, authorities);
            refreshedJwt = jwtProvider.generateToken(auth);
        }

        return UserProfileResponse.fromUser(saved, refreshedJwt);
    }

    @Override
    @Transactional
    public UserProfileResponse.AddressSummary addUserAddress(String jwt, AddressRequest request) throws UserException {
        User user = findUserProfileByJwt(jwt);

        Address address = new Address();
        applyAddressFields(address, request);
        address.setUser(user);

        Address saved = addressRepository.save(address);
        user.getAddress().add(saved);
        return UserProfileResponse.AddressSummary.fromAddress(saved);
    }

    @Override
    @Transactional
    public UserProfileResponse.AddressSummary updateUserAddress(String jwt, Long addressId, AddressRequest request) throws UserException {
        User user = findUserProfileByJwt(jwt);
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new IllegalArgumentException("Shipping address not found."));

        if (address.getUser() == null || !address.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("You do not have permission to modify this shipping address.");
        }

        applyAddressFields(address, request);
        Address saved = addressRepository.save(address);
        return UserProfileResponse.AddressSummary.fromAddress(saved);
    }

    @Override
    @Transactional
    public void deleteUserAddress(String jwt, Long addressId) throws UserException {
        User user = findUserProfileByJwt(jwt);
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new IllegalArgumentException("Shipping address not found."));

        if (address.getUser() == null || !address.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("You do not have permission to delete this shipping address.");
        }

        user.getAddress().removeIf(a -> a.getId() != null && a.getId().equals(addressId));
        address.setUser(null);
        addressRepository.save(address);
    }

    private void applyAddressFields(Address address, AddressRequest request) {
        address.setFirstName(request.getFirstName().trim());
        address.setLastName(request.getLastName().trim());
        address.setStreetAddress(request.getStreetAddress().trim());
        address.setCity(request.getCity().trim());
        address.setProvince(request.getProvince().trim());
        address.setZipCode(request.getZipCode().trim());
        address.setMobile(request.getMobile().trim());
    }

    // grant authority to user
    @Override 
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException{
        User user = userRepository.findByEmail(username); // username = email
        if (user == null){
            throw new UsernameNotFoundException("user not found with email - " + username);
        }

        List<GrantedAuthority> authorities = new ArrayList<>();
        if (user.getRole() != null && !user.getRole().isEmpty()){
            authorities.add(new SimpleGrantedAuthority(user.getRole()));
        }

        return new org.springframework.security.core.userdetails.User(user.getEmail(), user.getPassword(), authorities);
    }
}
