package com.it3180hust.response;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.it3180hust.model.Address;
import com.it3180hust.model.User;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserProfileResponse {

    private Long id;
    private String name;
    private String firstName;
    private String lastName;
    private String email;
    private String mobile;
    private String role;
    private LocalDateTime createdAt;
    private List<AddressSummary> addresses = new ArrayList<>();
    private String jwt;

    public UserProfileResponse() {
    }

    public static UserProfileResponse fromUser(User user, String refreshedJwt) {
        UserProfileResponse response = new UserProfileResponse();
        response.setId(user.getId());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setName(buildFullName(user.getFirstName(), user.getLastName(), user.getEmail()));
        response.setEmail(user.getEmail());
        response.setMobile(user.getMobile());
        response.setRole(user.getRole());
        response.setCreatedAt(user.getCreatedAt());

        List<AddressSummary> addressList = new ArrayList<>();
        if (user.getAddress() != null) {
            for (Address addr : user.getAddress()) {
                if (addr != null) {
                    addressList.add(AddressSummary.fromAddress(addr));
                }
            }
        }
        response.setAddresses(addressList);
        response.setJwt(refreshedJwt);
        return response;
    }

    private static String buildFullName(String firstName, String lastName, String email) {
        String first = firstName != null ? firstName.trim() : "";
        String last = lastName != null ? lastName.trim() : "";
        String combined = (first + " " + last).trim();
        if (!combined.isEmpty()) {
            return combined;
        }
        if (email != null && email.contains("@")) {
            return email.substring(0, email.indexOf('@'));
        }
        return email != null ? email : "";
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<AddressSummary> getAddresses() {
        return addresses;
    }

    public void setAddresses(List<AddressSummary> addresses) {
        this.addresses = addresses;
    }

    public String getJwt() {
        return jwt;
    }

    public void setJwt(String jwt) {
        this.jwt = jwt;
    }

    public static class AddressSummary {
        private Long id;
        private String firstName;
        private String lastName;
        private String streetAddress;
        private String city;
        private String province;
        private String zipCode;
        private String mobile;

        public AddressSummary() {
        }

        public static AddressSummary fromAddress(Address address) {
            AddressSummary summary = new AddressSummary();
            summary.setId(address.getId());
            summary.setFirstName(address.getFirstName());
            summary.setLastName(address.getLastName());
            summary.setStreetAddress(address.getStreetAddress());
            summary.setCity(address.getCity());
            summary.setProvince(address.getProvince());
            summary.setZipCode(address.getZipCode());
            summary.setMobile(address.getMobile());
            return summary;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getFirstName() {
            return firstName;
        }

        public void setFirstName(String firstName) {
            this.firstName = firstName;
        }

        public String getLastName() {
            return lastName;
        }

        public void setLastName(String lastName) {
            this.lastName = lastName;
        }

        public String getStreetAddress() {
            return streetAddress;
        }

        public void setStreetAddress(String streetAddress) {
            this.streetAddress = streetAddress;
        }

        public String getCity() {
            return city;
        }

        public void setCity(String city) {
            this.city = city;
        }

        public String getProvince() {
            return province;
        }

        public void setProvince(String province) {
            this.province = province;
        }

        public String getZipCode() {
            return zipCode;
        }

        public void setZipCode(String zipCode) {
            this.zipCode = zipCode;
        }

        public String getMobile() {
            return mobile;
        }

        public void setMobile(String mobile) {
            this.mobile = mobile;
        }
    }
}
