package com.it3180hust.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.it3180hust.model.Review;

public interface ReviewRepository extends JpaRepository<Review, Long>{
    
    @Query("SELECT r FROM Review r WHERE r.product.id=:productId")
    public List<Review> getAllProductsReview(@Param("productId") Long productId);

    @Query("SELECT r FROM Review r WHERE r.product.id = :productId AND r.user.id = :userId ORDER BY r.createdAt DESC, r.id DESC")
    public List<Review> findByUserIdAndProductId(@Param("userId") Long userId, @Param("productId") Long productId);
}