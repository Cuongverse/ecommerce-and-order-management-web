package com.it3180hust.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public class SkuRequest {
    private String skuCode;
    private String tierName;

    @NotNull(message = "Price is required!")
    @Positive(message = "Price must be greater than 0!")
    private Integer price;

    @PositiveOrZero(message = "Discounted price must be greater than or equal to 0!")
    private Integer discountedPrice;

    @PositiveOrZero(message = "Quantity must be greater than or equal to 0!")
    private Integer quantity;

    public SkuRequest() {
    }

    public SkuRequest(String skuCode, String tierName, Integer price, Integer discountedPrice, Integer quantity) {
        this.skuCode = skuCode;
        this.tierName = tierName;
        this.price = price;
        this.discountedPrice = discountedPrice;
        this.quantity = quantity;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public void setSkuCode(String skuCode) {
        this.skuCode = skuCode;
    }

    public String getTierName() {
        return tierName;
    }

    public void setTierName(String tierName) {
        this.tierName = tierName;
    }

    public Integer getPrice() {
        return price;
    }

    public void setPrice(Integer price) {
        this.price = price;
    }

    public Integer getDiscountedPrice() {
        return discountedPrice;
    }

    public void setDiscountedPrice(Integer discountedPrice) {
        this.discountedPrice = discountedPrice;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
