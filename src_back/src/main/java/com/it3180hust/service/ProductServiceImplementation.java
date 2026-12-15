package com.it3180hust.service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.it3180hust.exception.ProductException;
import com.it3180hust.model.Category;
import com.it3180hust.model.Product;
import com.it3180hust.model.Sku;
import com.it3180hust.repository.CategoryRepostiory;
import com.it3180hust.repository.ProductRepository;
import com.it3180hust.request.CreateProductRequest;
import com.it3180hust.request.UpdateProductRequest;

@Service
public class ProductServiceImplementation implements ProductService{

    private ProductRepository productRepository;
    private CategoryRepostiory categoryRepository;

    public ProductServiceImplementation(ProductRepository productRepository, UserService userService,
    CategoryRepostiory categoryRepostiory){
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepostiory;
    }
    
    @Override
    @Transactional
    public Product createProduct(CreateProductRequest req) {
        Category topLevel = categoryRepository.findByName(req.getTopLevelCategory());

        if (topLevel == null){
            Category topLevelCategory = new Category();
            topLevelCategory.setName(req.getTopLevelCategory());
            topLevelCategory.setLevel(1);
            topLevel = categoryRepository.save(topLevelCategory);
        }

        Category secondLevel = categoryRepository.
            findByNameAndParent(req.getSecondLevelCategory(), topLevel.getName());
        if (secondLevel == null){
            Category secondLevelCategory = new Category();
            secondLevelCategory.setName(req.getSecondLevelCategory());
            secondLevelCategory.setLevel(2);
            secondLevelCategory.setParentCategory(topLevel);
            secondLevel = categoryRepository.save(secondLevelCategory);
        }

        Category thirdLevel = categoryRepository.
            findByNameAndParent(req.getThirdLevelCategory(), secondLevel.getName());
        if (thirdLevel == null){
            Category thirdLevelCategory = new Category();
            thirdLevelCategory.setName(req.getThirdLevelCategory());
            thirdLevelCategory.setLevel(3);
            thirdLevelCategory.setParentCategory(secondLevel);
            thirdLevel = categoryRepository.save(thirdLevelCategory);
        }
        
        Product product = new Product();
        product.setTitle(req.getTitle());
        product.setDescription(req.getDescription());
        product.setPrice(req.getPrice());
        product.setDiscountedPrice(req.getDiscountedPrice());
        product.setImageUrl(req.getImageUrl());
        product.setBrand(req.getBrand());
        product.setSizes(req.getSize());
        product.setQuantity(req.getQuantity());
        product.setPhysicalQuantity(req.getQuantity());
        product.setCategory(thirdLevel);
        product.setCreatedAt(LocalDateTime.now());

        Product savedProduct = productRepository.save(product);

        return savedProduct;
    }

    @Override
    @Transactional
    public String deleteProduct(Long productId) throws ProductException {
        Product product = findProductById(productId);
        product.getSizes().clear();
        productRepository.delete(product);
        productRepository.flush();
        return "Product Deleted Successfully.";
    }

    @Override
    public List<Product> findProductByCategory(String category) {
        return productRepository.findProductByCategory(category);
    }

    @Override
    public Product findProductById(Long id) throws ProductException {
        Optional<Product> opt = productRepository.findById(id);

        if(opt.isPresent()){
            return opt.get();
        }
        throw new ProductException("Product Not Found With Id - " + id);
    }

    @Override
    public Page<Product> getAllProducts(String category, List<String> sizes, Integer minPrice,
            Integer maxPrice, Integer minDiscount, String sort, String stock, Integer pageNumber, Integer pageSize) {

        int safePage = (pageNumber == null || pageNumber < 0) ? 0 : pageNumber;
        int safeSize = (pageSize == null || pageSize <= 0) ? 10 : pageSize;
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        List<Product> products = productRepository.filterProducts(category, minPrice, maxPrice, minDiscount, sort);

        if (sizes != null && !sizes.isEmpty()) {
            List<String> wanted = sizes.stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(s -> s.trim().toLowerCase())
                    .collect(Collectors.toList());
            if (!wanted.isEmpty()) {
                products = products.stream().filter(p -> {
                    boolean matchesSku = p.getSkus() != null && p.getSkus().stream()
                            .anyMatch(sku -> sku.getTierName() != null && wanted.contains(sku.getTierName().trim().toLowerCase()));
                    boolean matchesSize = p.getSizes() != null && p.getSizes().stream()
                            .anyMatch(sz -> sz.getName() != null && wanted.contains(sz.getName().trim().toLowerCase()));
                    return matchesSku || matchesSize;
                }).collect(Collectors.toList());
            }
        }

        if (stock != null){
            if (stock.equals("in_stock")){
                products = products.stream().filter(p -> p.getQuantity() > 0).collect(Collectors.toList());
            }
            else if(stock.equals("out_of_stock")){
                products = products.stream().filter(p -> p.getQuantity() < 1).collect(Collectors.toList());
            }
        }

        int startIndex = (int) pageable.getOffset();
        int endIndex = Math.min(startIndex + pageable.getPageSize(), products.size());

        List<Product> pageContent = (startIndex <= endIndex) ? products.subList(startIndex, endIndex) : Collections.emptyList();

        Page<Product> filteredProducts = new PageImpl<>(pageContent, pageable, products.size());

        return filteredProducts;
    }

    @Override
    @Transactional
    public Product updateProduct(Long productId, UpdateProductRequest req) throws ProductException {
        Product product = findProductById(productId);
        int reservedQuantity = product.getReservedQuantity();

        if (req.getTitle() != null) product.setTitle(req.getTitle());
        if (req.getDescription() != null) product.setDescription(req.getDescription());
        if (req.getBrand() != null) product.setBrand(req.getBrand());
        if (req.getImageUrl() != null) product.setImageUrl(req.getImageUrl());
        if (req.getSizes() != null) product.setSizes(req.getSizes());

        boolean priceChanged = req.getPrice() != null || req.getDiscountedPrice() != null;
        if (req.getPrice() != null) {
            if (req.getPrice() < 0) throw new ProductException("Price cannot be negative.");
            product.setPrice(req.getPrice());
        }
        if (req.getDiscountedPrice() != null) {
            if (req.getDiscountedPrice() < 0) throw new ProductException("Discounted price cannot be negative.");
            product.setDiscountedPrice(req.getDiscountedPrice());
        }
        if (req.getQuantity() != null) {
            if (req.getQuantity() < 0) throw new ProductException("Quantity cannot be negative.");
            product.setQuantity(req.getQuantity());
            product.setPhysicalQuantity(req.getQuantity() + reservedQuantity);
        } else {
            product.setReservedQuantity(reservedQuantity);
            product.setPhysicalQuantity(product.getQuantity() + reservedQuantity);
        }

        product.calculateDiscountPercent();

        if (priceChanged && product.getSkus() != null && !product.getSkus().isEmpty()
                && product.getPrice() > 0 && product.getDiscountedPrice() > 0) {
            double ratio = Math.min(1.0, (double) product.getDiscountedPrice() / product.getPrice());
            for (Sku sku : product.getSkus()) {
                if (sku != null && sku.getPrice() > 0) {
                    int raw = (int) Math.round(sku.getPrice() * ratio);
                    int rounded = ((raw + 500) / 1000) * 1000;
                    sku.setDiscountedPrice(Math.max(1000, Math.min(sku.getPrice(), rounded)));
                }
            }
        }

        return productRepository.save(product);
    }

    @Override 
    public List<Product> findAllProducts() {
        return productRepository.findAll();
    }
    
    @Override
    public List<Product> findProductByKeyword(String keyword){
        return productRepository.findProductByKeyword(keyword);
    }
}
