package com.it3180hust.request;

import java.util.Set;

import com.it3180hust.model.Size;

/**
 * Partial-update DTO for products. Boxed numeric fields ensure omitted JSON
 * properties remain null and do not overwrite existing product values with 0.
 */
public class UpdateProductRequest {
    private String title;
    private String description;
    private Integer price;
    private Integer discountedPrice;
    private Double discountedPercent;
    private Integer quantity;
    private String brand;
    private String imageUrl;
    private Set<Size> sizes;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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

    public Double getDiscountedPercent() {
        return discountedPercent;
    }

    public void setDiscountedPercent(Double discountedPercent) {
        this.discountedPercent = discountedPercent;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public Set<Size> getSizes() {
        return sizes;
    }

    public void setSizes(Set<Size> sizes) {
        this.sizes = sizes;
    }
}
