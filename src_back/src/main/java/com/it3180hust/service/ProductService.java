package com.it3180hust.service;

import java.util.List;

import org.springframework.data.domain.Page;

import com.it3180hust.exception.ProductException;
import com.it3180hust.model.Product;
import com.it3180hust.model.Sku;
import com.it3180hust.request.CreateProductRequest;
import com.it3180hust.request.SkuRequest;
import com.it3180hust.request.UpdateProductRequest;

public interface ProductService {
    public Product createProduct(CreateProductRequest req);

    public String deleteProduct(Long productId) throws ProductException;

    public Product updateProduct(Long productId, UpdateProductRequest req) throws ProductException;

    public Product findProductById(Long id) throws ProductException;

    public List<Product> findProductByCategory(String category);

    public Page<Product> getAllProducts(String category, List<String> sizes, Integer minPrice, Integer maxPrice, Integer minDiscount,
        String sort, String stock, Integer pageNumber, Integer pageSize);

    public List<Product> findAllProducts();

    public List<Product> findProductByKeyword(String keyword);

    public List<Sku> getProductSkus(Long productId) throws ProductException;

    public Product addSkuToProduct(Long productId, SkuRequest req) throws ProductException;

    public Product updateProductSku(Long productId, Long skuId, SkuRequest req) throws ProductException;

    public Product deleteProductSku(Long productId, Long skuId) throws ProductException;
}
