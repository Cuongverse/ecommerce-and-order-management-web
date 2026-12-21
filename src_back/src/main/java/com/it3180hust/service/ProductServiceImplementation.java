package com.it3180hust.service;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.it3180hust.exception.ProductException;
import com.it3180hust.model.Category;
import com.it3180hust.model.Product;
import com.it3180hust.model.Size;
import com.it3180hust.model.Sku;
import com.it3180hust.repository.CartItemRepository;
import com.it3180hust.repository.CategoryRepostiory;
import com.it3180hust.repository.ProductRepository;
import com.it3180hust.repository.SkuRepository;
import com.it3180hust.request.CreateProductRequest;
import com.it3180hust.request.SkuRequest;
import com.it3180hust.request.UpdateProductRequest;

@Service
public class ProductServiceImplementation implements ProductService{

    private final ProductRepository productRepository;
    private final CategoryRepostiory categoryRepository;
    private final SkuRepository skuRepository;
    private final CartItemRepository cartItemRepository;

    public ProductServiceImplementation(ProductRepository productRepository, UserService userService,
            CategoryRepostiory categoryRepostiory, SkuRepository skuRepository,
            CartItemRepository cartItemRepository){
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepostiory;
        this.skuRepository = skuRepository;
        this.cartItemRepository = cartItemRepository;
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
        product.setDiscountedPrice(req.getDiscountedPrice() > 0 ? req.getDiscountedPrice() : req.getPrice());
        product.setImageUrl(req.getImageUrl());
        product.setBrand(req.getBrand());
        product.setSizes(req.getSize() != null ? new HashSet<>(req.getSize()) : new HashSet<>());
        product.setQuantity(Math.max(0, req.getQuantity()));
        product.setPhysicalQuantity(Math.max(0, req.getQuantity()));
        product.setReservedQuantity(0);
        product.setCategory(thirdLevel);
        product.setCreatedAt(LocalDateTime.now());
        product.setSkus(new ArrayList<>());

        List<SkuRequest> requestedSkus = req.getSkus();
        if (requestedSkus != null && !requestedSkus.isEmpty()) {
            Set<String> pendingCodes = new HashSet<>();
            Set<String> pendingTiers = new HashSet<>();
            for (SkuRequest skuReq : requestedSkus) {
                Sku sku = buildValidatedSku(product, skuReq, null, pendingCodes, pendingTiers);
                product.getSkus().add(sku);
            }
            syncProductFromSkus(product);
        } else if (req.getPrice() > 0) {
            int basePrice = req.getPrice();
            int discPrice = req.getDiscountedPrice() > 0 && req.getDiscountedPrice() <= basePrice
                    ? req.getDiscountedPrice()
                    : basePrice;
            SkuRequest initialSku = new SkuRequest(null, null, basePrice, discPrice, Math.max(0, req.getQuantity()));
            Sku sku = buildValidatedSku(product, initialSku, null, new HashSet<>(), new HashSet<>());
            product.getSkus().add(sku);
            syncProductFromSkus(product);
        }

        return productRepository.saveAndFlush(product);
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

        boolean priceChanged = (req.getPrice() != null && !req.getPrice().equals(product.getPrice()))
                || (req.getDiscountedPrice() != null && !req.getDiscountedPrice().equals(product.getDiscountedPrice()));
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
    public List<Sku> getProductSkus(Long productId) throws ProductException {
        findProductById(productId);
        return skuRepository.findByProductIdOrderByPriceAsc(productId);
    }

    @Override
    @Transactional
    public Product addSkuToProduct(Long productId, SkuRequest req) throws ProductException {
        Product product = findProductById(productId);
        if (product.getSkus() == null) {
            product.setSkus(new ArrayList<>());
        }

        Set<String> existingTiers = product.getSkus().stream()
                .filter(s -> s.getTierName() != null)
                .map(s -> s.getTierName().trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        Sku sku;
        try {
            sku = buildValidatedSku(product, req, null, new HashSet<>(), existingTiers);
        } catch (IllegalArgumentException e) {
            throw new ProductException(e.getMessage());
        }

        product.getSkus().add(sku);
        syncProductFromSkus(product);
        return productRepository.saveAndFlush(product);
    }

    @Override
    @Transactional
    public Product updateProductSku(Long productId, Long skuId, SkuRequest req) throws ProductException {
        Product product = findProductById(productId);
        if (product.getSkus() == null) {
            throw new ProductException("SKU not found for this product.");
        }

        Sku target = product.getSkus().stream()
                .filter(s -> skuId != null && skuId.equals(s.getId()))
                .findFirst()
                .orElseThrow(() -> new ProductException("SKU not found with id - " + skuId));

        Set<String> otherTiers = product.getSkus().stream()
                .filter(s -> !skuId.equals(s.getId()) && s.getTierName() != null)
                .map(s -> s.getTierName().trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        Sku validated;
        try {
            validated = buildValidatedSku(product, req, skuId, new HashSet<>(), otherTiers);
        } catch (IllegalArgumentException e) {
            throw new ProductException(e.getMessage());
        }

        target.setSkuCode(validated.getSkuCode());
        target.setTierName(validated.getTierName());
        target.setPrice(validated.getPrice());
        target.setDiscountedPrice(validated.getDiscountedPrice());
        target.setQuantity(validated.getQuantity());

        syncProductFromSkus(product);
        return productRepository.saveAndFlush(product);
    }

    @Override
    @Transactional
    public Product deleteProductSku(Long productId, Long skuId) throws ProductException {
        Product product = findProductById(productId);
        if (product.getSkus() == null) {
            throw new ProductException("SKU not found for this product.");
        }

        Sku target = product.getSkus().stream()
                .filter(s -> skuId != null && skuId.equals(s.getId()))
                .findFirst()
                .orElseThrow(() -> new ProductException("SKU not found with id - " + skuId));

        if (cartItemRepository.existsBySkuId(skuId)) {
            throw new DataIntegrityViolationException("Cannot delete this SKU because it is currently linked to an active cart.");
        }

        product.getSkus().remove(target);
        syncProductFromSkus(product);
        return productRepository.saveAndFlush(product);
    }

    @Override 
    public List<Product> findAllProducts() {
        return productRepository.findAll();
    }
    
    @Override
    public List<Product> findProductByKeyword(String keyword){
        return productRepository.findProductByKeyword(keyword);
    }

    private Sku buildValidatedSku(Product product, SkuRequest req, Long editingSkuId,
            Set<String> pendingCodes, Set<String> usedTierNames) {
        if (req == null) {
            throw new IllegalArgumentException("SKU payload must not be null.");
        }
        if (req.getPrice() == null || req.getPrice() <= 0) {
            throw new IllegalArgumentException("SKU price must be a whole number greater than 0.");
        }
        int price = req.getPrice();
        int discountedPrice = (req.getDiscountedPrice() == null || req.getDiscountedPrice() == 0)
                ? price
                : req.getDiscountedPrice();
        if (discountedPrice < 0 || discountedPrice > price) {
            throw new IllegalArgumentException("SKU discounted price must be between 1 and the original price.");
        }
        int quantity = req.getQuantity() == null ? 0 : req.getQuantity();
        if (quantity < 0) {
            throw new IllegalArgumentException("SKU stock quantity cannot be negative.");
        }

        String tierName = (req.getTierName() != null && !req.getTierName().trim().isEmpty())
                ? req.getTierName().trim()
                : formatVndTier(price);
        String tierKey = tierName.toLowerCase(Locale.ROOT);
        if (usedTierNames.contains(tierKey)) {
            throw new IllegalArgumentException("A SKU with tier '" + tierName + "' already exists for this product.");
        }
        usedTierNames.add(tierKey);

        String skuCode;
        if (req.getSkuCode() != null && !req.getSkuCode().trim().isEmpty()) {
            skuCode = req.getSkuCode().trim().toUpperCase(Locale.ROOT);
            if (isSkuCodeTaken(skuCode, editingSkuId, pendingCodes)) {
                throw new IllegalArgumentException("SKU code '" + skuCode + "' already exists.");
            }
        } else {
            skuCode = generateUniqueSkuCode(product.getTitle(), price, editingSkuId, pendingCodes);
        }
        pendingCodes.add(skuCode.toLowerCase(Locale.ROOT));

        Sku sku = new Sku();
        sku.setProduct(product);
        sku.setSkuCode(skuCode);
        sku.setTierName(tierName);
        sku.setPrice(price);
        sku.setDiscountedPrice(discountedPrice);
        sku.setQuantity(quantity);
        return sku;
    }

    private boolean isSkuCodeTaken(String code, Long editingSkuId, Set<String> pendingCodes) {
        String key = code.toLowerCase(Locale.ROOT);
        if (pendingCodes.contains(key)) {
            return true;
        }
        return editingSkuId != null
                ? skuRepository.existsBySkuCodeIgnoreCaseAndIdNot(code, editingSkuId)
                : skuRepository.existsBySkuCodeIgnoreCase(code);
    }

    private String generateUniqueSkuCode(String title, int price, Long editingSkuId, Set<String> pendingCodes) {
        String slug = (title != null ? title : "ITEM")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        if (slug.isEmpty()) {
            slug = "ITEM";
        }
        if (slug.length() > 40) {
            slug = slug.substring(0, 40).replaceAll("-$", "");
        }

        String priceTag;
        if (price >= 1_000_000 && price % 1_000_000 == 0) {
            priceTag = (price / 1_000_000) + "M";
        } else if (price >= 1_000 && price % 1_000 == 0) {
            priceTag = (price / 1_000) + "K";
        } else {
            priceTag = String.valueOf(price);
        }

        String base = slug + "-" + priceTag;
        String candidate = base;
        int suffix = 2;
        while (isSkuCodeTaken(candidate, editingSkuId, pendingCodes)) {
            candidate = base + "-" + suffix;
            suffix++;
        }
        return candidate;
    }

    private String formatVndTier(int price) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator('.');
        DecimalFormat formatter = new DecimalFormat("#,###", symbols);
        return formatter.format(price) + " VND";
    }

    private void syncProductFromSkus(Product product) {
        List<Sku> skus = product.getSkus();
        if (skus == null || skus.isEmpty()) {
            if (product.getSizes() != null) {
                product.getSizes().clear();
            }
            product.setQuantity(0);
            product.setPhysicalQuantity(product.getReservedQuantity());
            return;
        }

        Comparator<Sku> byEffectivePrice = Comparator
                .comparingInt((Sku s) -> s.getDiscountedPrice() > 0 ? s.getDiscountedPrice() : s.getPrice())
                .thenComparingInt(Sku::getPrice);
        skus.sort(byEffectivePrice);

        int totalQuantity = skus.stream().mapToInt(s -> Math.max(0, s.getQuantity())).sum();
        product.setQuantity(totalQuantity);
        product.setPhysicalQuantity(totalQuantity + product.getReservedQuantity());

        if (product.getSizes() == null) {
            product.setSizes(new HashSet<>());
        } else {
            product.getSizes().clear();
        }
        for (Sku sku : skus) {
            product.getSizes().add(new Size(sku.getTierName(), Math.max(0, sku.getQuantity())));
        }

        Sku lowest = skus.stream()
                .filter(s -> s.getQuantity() > 0)
                .min(byEffectivePrice)
                .orElseGet(() -> skus.stream().min(byEffectivePrice).orElse(null));
        if (lowest != null) {
            product.setPrice(lowest.getPrice());
            product.setDiscountedPrice(lowest.getDiscountedPrice() > 0 ? lowest.getDiscountedPrice() : lowest.getPrice());
            product.calculateDiscountPercent();
        }
    }
}
