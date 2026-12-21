package com.it3180hust.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.it3180hust.model.Sku;

public interface SkuRepository extends JpaRepository<Sku, Long> {

    boolean existsBySkuCodeIgnoreCase(String skuCode);

    boolean existsBySkuCodeIgnoreCaseAndIdNot(String skuCode, Long id);

    List<Sku> findByProductIdOrderByPriceAsc(Long productId);
}
