package com.it3180hust.controller;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.it3180hust.exception.ProductException;
import com.it3180hust.model.Product;
import com.it3180hust.model.Sku;
import com.it3180hust.request.CreateProductRequest;
import com.it3180hust.request.SkuRequest;
import com.it3180hust.request.UpdateProductRequest;
import com.it3180hust.response.ApiResponse;
import com.it3180hust.service.ProductService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {
    
    private final ProductService productService;

    public AdminProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping("")
    public ResponseEntity<Product> createProduct(@Valid @RequestBody CreateProductRequest req){
        Product product = productService.createProduct(req);
        return new ResponseEntity<Product>(product,HttpStatus.CREATED);
    }

    @DeleteMapping("/{productId}/delete")
    public ResponseEntity<ApiResponse> deleteProduct(@PathVariable Long productId) throws ProductException{
        ApiResponse res = new ApiResponse();
        try {
            productService.deleteProduct(productId);
            res.setMessage("Product deleted successfully.");
            res.setStatus(true);
            return new ResponseEntity<>(res, HttpStatus.OK);
        } catch (DataIntegrityViolationException e) {
            res.setMessage("Cannot delete this product because it is linked to existing orders or carts.");
            res.setStatus(false);
            return new ResponseEntity<>(res, HttpStatus.CONFLICT);
        }
    }

    @GetMapping("/all")
    public ResponseEntity<List<Product>> findAllProduct(){
        List<Product> products = productService.findAllProducts();

        return new ResponseEntity<>(products,HttpStatus.OK);
    }

    @PutMapping("/{productId}/update")
    public ResponseEntity<Product> updateProduct(@RequestBody UpdateProductRequest req, @PathVariable Long productId) throws ProductException {
        Product product = productService.updateProduct(productId, req);
        return new ResponseEntity<>(product, HttpStatus.OK);
    }

    @PostMapping("/creates")
    public ResponseEntity<ApiResponse> createMultipleProduct(@RequestBody CreateProductRequest[] req){
        for (CreateProductRequest product : req){
            productService.createProduct(product);
        }
        ApiResponse res = new ApiResponse();
        res.setMessage("Products created successfully");
        // set status về true nếu tạo thành công
        res.setStatus(true);
        return new ResponseEntity<ApiResponse>(res,HttpStatus.CREATED);
    }

    @GetMapping("/{productId}/skus")
    public ResponseEntity<List<Sku>> getProductSkus(@PathVariable Long productId) throws ProductException {
        List<Sku> skus = productService.getProductSkus(productId);
        return new ResponseEntity<>(skus, HttpStatus.OK);
    }

    @PostMapping("/{productId}/skus")
    public ResponseEntity<Product> addSkuToProduct(@PathVariable Long productId,
            @Valid @RequestBody SkuRequest req) throws ProductException {
        Product product = productService.addSkuToProduct(productId, req);
        return new ResponseEntity<>(product, HttpStatus.CREATED);
    }

    @PutMapping("/{productId}/skus/{skuId}")
    public ResponseEntity<Product> updateProductSku(@PathVariable Long productId,
            @PathVariable Long skuId,
            @Valid @RequestBody SkuRequest req) throws ProductException {
        Product product = productService.updateProductSku(productId, skuId, req);
        return new ResponseEntity<>(product, HttpStatus.OK);
    }

    @DeleteMapping("/{productId}/skus/{skuId}")
    public ResponseEntity<?> deleteProductSku(@PathVariable Long productId,
            @PathVariable Long skuId) throws ProductException {
        try {
            Product product = productService.deleteProductSku(productId, skuId);
            return new ResponseEntity<>(product, HttpStatus.OK);
        } catch (DataIntegrityViolationException e) {
            ApiResponse res = new ApiResponse();
            res.setMessage("Cannot delete this SKU because it is currently linked to an active cart.");
            res.setStatus(false);
            return new ResponseEntity<>(res, HttpStatus.CONFLICT);
        }
    }
}
