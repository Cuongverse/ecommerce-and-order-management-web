package com.it3180hust.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class AddressRequest {

    @NotBlank(message = "Recipient first name is required.")
    @Size(max = 100, message = "First name must be at most 100 characters.")
    private String firstName;

    @NotBlank(message = "Recipient last name is required.")
    @Size(max = 100, message = "Last name must be at most 100 characters.")
    private String lastName;

    @NotBlank(message = "Street address is required.")
    @Size(max = 255, message = "Street address must be at most 255 characters.")
    private String streetAddress;

    @NotBlank(message = "City is required.")
    @Size(max = 100, message = "City must be at most 100 characters.")
    private String city;

    @NotBlank(message = "Province is required.")
    @Size(max = 100, message = "Province must be at most 100 characters.")
    private String province;

    @NotBlank(message = "Zip code is required.")
    @Size(max = 20, message = "Zip code must be at most 20 characters.")
    private String zipCode;

    @NotBlank(message = "Mobile number is required.")
    @Size(max = 20, message = "Mobile number must be at most 20 characters.")
    @Pattern(
            regexp = "^[0-9+\\-\\s()]{8,20}$",
            message = "Mobile number must contain 8 to 20 digits or phone symbols."
    )
    private String mobile;

    public AddressRequest() {
    }

    public AddressRequest(String firstName, String lastName, String streetAddress,
                          String city, String province, String zipCode, String mobile) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.streetAddress = streetAddress;
        this.city = city;
        this.province = province;
        this.zipCode = zipCode;
        this.mobile = mobile;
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
