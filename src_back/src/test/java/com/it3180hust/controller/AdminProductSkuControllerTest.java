package com.it3180hust.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;

import com.it3180hust.exception.ProductException;
import com.it3180hust.model.Cart;
import com.it3180hust.model.CartItem;
import com.it3180hust.model.Product;
import com.it3180hust.model.Sku;
import com.it3180hust.model.User;
import com.it3180hust.repository.CartItemRepository;
import com.it3180hust.repository.CartRepository;
import com.it3180hust.repository.UserRepository;
import com.it3180hust.request.CreateProductRequest;
import com.it3180hust.request.SkuRequest;
import com.it3180hust.response.ApiResponse;

@SpringBootTest
@Transactional
class AdminProductSkuControllerTest {

    @Autowired
    private AdminProductController adminProductController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Test
    void createProductWithMultiplePriceBasedSkusSyncsSpuTotalsAndSizes() {
        CreateProductRequest req = baseCreateRequest("PlayStation Plus Gift Card");
        req.setPrice(200000);
        req.setDiscountedPrice(190000);
        req.setQuantity(10);
        req.setSkus(List.of(
                new SkuRequest(null, null, 200000, 190000, 25),
                new SkuRequest(null, "500.000 VND", 500000, 475000, 15),
                new SkuRequest("PSPLUS-CUSTOM-1M", "1.000.000 VND", 1000000, 950000, 10)
        ));

        ResponseEntity<Product> response = adminProductController.createProduct(req);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());

        Product created = response.getBody();
        assertNotNull(created);
        assertEquals(3, created.getSkus().size());
        assertEquals(50, created.getQuantity());
        assertEquals(50, created.getPhysicalQuantity());
        assertEquals(3, created.getSizes().size());
        assertEquals(200000, created.getPrice());
        assertEquals(190000, created.getDiscountedPrice());

        Sku tier1 = created.getSkus().get(0);
        assertEquals("200.000 VND", tier1.getTierName());
        assertTrue(tier1.getSkuCode().endsWith("-200K"));
        assertEquals("PSPLUS-CUSTOM-1M", created.getSkus().get(2).getSkuCode());
    }

    @Test
    void addUpdateAndDeleteSkusUnderExistingSpuWorkEndToEnd() throws Exception {
        CreateProductRequest req = baseCreateRequest("Riot Access Card");
        req.setPrice(100000);
        req.setDiscountedPrice(95000);
        req.setQuantity(20);

        Product spu = adminProductController.createProduct(req).getBody();
        assertNotNull(spu);
        assertEquals(1, spu.getSkus().size());
        assertEquals("100.000 VND", spu.getSkus().get(0).getTierName());

        // Add a new price-based SKU to the existing SPU
        SkuRequest addReq = new SkuRequest(null, null, 300000, 285000, 30);
        ResponseEntity<Product> addedRes = adminProductController.addSkuToProduct(spu.getId(), addReq);
        assertEquals(HttpStatus.CREATED, addedRes.getStatusCode());
        Product afterAdd = addedRes.getBody();
        assertNotNull(afterAdd);
        assertEquals(2, afterAdd.getSkus().size());
        assertEquals(50, afterAdd.getQuantity());

        Sku newSku = afterAdd.getSkus().stream()
                .filter(s -> "300.000 VND".equals(s.getTierName()))
                .findFirst()
                .orElseThrow();
        assertEquals(285000, newSku.getDiscountedPrice());
        assertEquals(30, newSku.getQuantity());

        // Duplicate tier name under same SPU is rejected
        SkuRequest dupTierReq = new SkuRequest(null, "300.000 VND", 300000, 290000, 5);
        assertThrows(ProductException.class, () -> adminProductController.addSkuToProduct(spu.getId(), dupTierReq));

        // Invalid discountedPrice > price is rejected
        SkuRequest invalidPriceReq = new SkuRequest(null, "400.000 VND", 400000, 450000, 5);
        assertThrows(ProductException.class, () -> adminProductController.addSkuToProduct(spu.getId(), invalidPriceReq));

        // Update the added SKU
        SkuRequest updateReq = new SkuRequest(newSku.getSkuCode(), "350.000 VND", 350000, 320000, 40);
        ResponseEntity<Product> updatedRes = adminProductController.updateProductSku(spu.getId(), newSku.getId(), updateReq);
        assertEquals(HttpStatus.OK, updatedRes.getStatusCode());
        Product afterUpdate = updatedRes.getBody();
        assertNotNull(afterUpdate);
        assertEquals(60, afterUpdate.getQuantity());
        Sku updatedSku = afterUpdate.getSkus().stream()
                .filter(s -> newSku.getId().equals(s.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals("350.000 VND", updatedSku.getTierName());
        assertEquals(350000, updatedSku.getPrice());
        assertEquals(320000, updatedSku.getDiscountedPrice());

        // List SKUs via GET endpoint
        ResponseEntity<List<Sku>> listRes = adminProductController.getProductSkus(spu.getId());
        assertEquals(HttpStatus.OK, listRes.getStatusCode());
        assertEquals(2, listRes.getBody().size());

        // Delete the added SKU
        ResponseEntity<?> delRes = adminProductController.deleteProductSku(spu.getId(), newSku.getId());
        assertEquals(HttpStatus.OK, delRes.getStatusCode());
        Product afterDelete = (Product) delRes.getBody();
        assertNotNull(afterDelete);
        assertEquals(1, afterDelete.getSkus().size());
        assertEquals(20, afterDelete.getQuantity());
    }

    @Test
    void deletingSkuReferencedByActiveCartReturnsConflict() throws Exception {
        CreateProductRequest req = baseCreateRequest("EA Play Voucher");
        req.setPrice(250000);
        req.setDiscountedPrice(240000);
        req.setQuantity(15);

        Product spu = adminProductController.createProduct(req).getBody();
        assertNotNull(spu);
        Sku sku = spu.getSkus().get(0);

        User user = new User();
        user.setEmail("sku-cart-guard@example.com");
        user.setFirstName("Cart");
        user.setLastName("Guard");
        user.setRole("ROLE_USER");
        user = userRepository.saveAndFlush(user);

        Cart cart = new Cart();
        cart.setUser(user);
        cart = cartRepository.saveAndFlush(cart);

        CartItem cartItem = new CartItem();
        cartItem.setCart(cart);
        cartItem.setProduct(spu);
        cartItem.setSku(sku);
        cartItem.setSize(sku.getTierName());
        cartItem.setQuantity(1);
        cartItem.setPrice(sku.getPrice());
        cartItem.setDiscountedPrice(sku.getDiscountedPrice());
        cartItem.setUserId(user.getId());
        cartItemRepository.saveAndFlush(cartItem);

        ResponseEntity<?> res = adminProductController.deleteProductSku(spu.getId(), sku.getId());
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
        ApiResponse body = (ApiResponse) res.getBody();
        assertNotNull(body);
        assertTrue(body.getMessage().toLowerCase().contains("cart"));
    }

    private CreateProductRequest baseCreateRequest(String title) {
        CreateProductRequest req = new CreateProductRequest();
        req.setTitle(title);
        req.setDescription("Test description for " + title);
        req.setImageUrl("steam.webp");
        req.setBrand("TestBrand");
        req.setTopLevelCategory("Gaming");
        req.setSecondLevelCategory("Gift Cards");
        req.setThirdLevelCategory("Wallet");
        return req;
    }
}
