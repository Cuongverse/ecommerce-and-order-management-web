package com.it3180hust.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.it3180hust.exception.ProductException;
import com.it3180hust.model.Cart;
import com.it3180hust.model.CartItem;
import com.it3180hust.model.Product;
import com.it3180hust.model.User;
import com.it3180hust.repository.CartItemRepository;
import com.it3180hust.repository.CartRepository;
import com.it3180hust.repository.UserRepository;
import com.it3180hust.request.AddItemRequest;

@Service 
public class CartServiceImplementation implements CartService {
    private CartRepository cartRepository;
    private CartItemService cartItemService;
    private ProductService productService;
    private CartItemRepository cartItemRepository;
    private UserRepository userRepository;

    public CartServiceImplementation(CartRepository cartRepository, CartItemService cartItemService,
            ProductService productService, CartItemRepository cartItemRepository,
            UserRepository userRepository) {
        this.cartRepository = cartRepository;
        this.cartItemService = cartItemService;
        this.productService = productService;
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
    }

    @Override
    public Cart createCart(User user) {
        Cart cart = new Cart();
        cart.setUser(user);
        
        Cart savedCart = cartRepository.save(cart);
        
        return savedCart;
    }

    @Override
    @Transactional
    public String addCartItem(Long userId, AddItemRequest req) throws ProductException {
        if (req.getQuantity() <= 0) {
            throw new ProductException("Quantity must be at least 1.");
        }

        Cart cart = cartRepository.findByUserId(userId);
        if (cart == null) {
            User user = userRepository.findById(userId).orElse(null);
            if (user != null) {
                cart = createCart(user);
            }
        }

        Product product = productService.findProductById(req.getProductId());
        var matchedSku = product.findSkuBySize(req.getSize());
        int availableStock = matchedSku != null
                ? Math.min(product.getQuantity(), matchedSku.getQuantity())
                : product.getQuantity();

        CartItem isPresent = cartItemService.isCartItemExist(cart, product, req.getSize(), userId);
        int requestedTotal = (isPresent != null ? isPresent.getQuantity() : 0) + req.getQuantity();
        if (availableStock < requestedTotal) {
            throw new ProductException("Not enough stock available (remaining: " + Math.max(0, availableStock) + ").");
        }

        if(isPresent == null){
            CartItem cartItem = new CartItem();
            cartItem.setProduct(product);
            cartItem.setCart(cart);
            cartItem.setUserId(userId);
            cartItem.setQuantity(req.getQuantity());
            cartItem.setSize(req.getSize());
            cartItem.setSku(matchedSku);
            long totalBase = (long) req.getQuantity() * product.getUnitPriceForSize(req.getSize());
            long totalDisc = (long) req.getQuantity() * product.getUnitDiscountedPriceForSize(req.getSize());
            if (totalBase > Integer.MAX_VALUE || totalDisc > Integer.MAX_VALUE) {
                throw new ProductException("Cart item total exceeds maximum supported amount.");
            }
            cartItem.setPrice((int) totalBase);
            cartItem.setDiscountedPrice((int) totalDisc);

            CartItem createdCartItem = cartItemService.createCartItem(cartItem);
            if (cart.getCartItems() == null) {
                cart.setCartItems(new java.util.HashSet<>());
            }
            cart.getCartItems().add(createdCartItem);

        }
        else{
            isPresent.setQuantity(requestedTotal);
            isPresent.setSku(matchedSku);
            long totalBase = (long) requestedTotal * product.getUnitPriceForSize(isPresent.getSize());
            long totalDisc = (long) requestedTotal * product.getUnitDiscountedPriceForSize(isPresent.getSize());
            if (totalBase > Integer.MAX_VALUE || totalDisc > Integer.MAX_VALUE) {
                throw new ProductException("Cart item total exceeds maximum supported amount.");
            }
            isPresent.setPrice((int) totalBase);
            isPresent.setDiscountedPrice((int) totalDisc);
            cartItemRepository.save(isPresent);
        }

        return "Item Added to Cart";
    }

    @Override
    @Transactional
    public Cart findUserCart(Long userId) {
        Cart cart = cartRepository.findByUserId(userId);
        if (cart == null) {
            User user = userRepository.findById(userId).orElse(null);
            if (user != null) {
                cart = createCart(user);
            } else {
                return null;
            }
        }

        long totalPrice = 0L;
        long totalDiscountedPrice = 0L;
        int totalItem = 0;

        if (cart.getCartItems() == null) {
            cart.setCartItems(new java.util.HashSet<>());
        }

        for (CartItem ci : cart.getCartItems()){
            if (ci.getProduct() != null && ci.getQuantity() > 0) {
                long lineBase = (long) ci.getProduct().getUnitPriceForSize(ci.getSize()) * ci.getQuantity();
                long lineDisc = (long) ci.getProduct().getUnitDiscountedPriceForSize(ci.getSize()) * ci.getQuantity();
                if (lineBase <= Integer.MAX_VALUE && lineDisc <= Integer.MAX_VALUE) {
                    ci.setPrice((int) lineBase);
                    ci.setDiscountedPrice((int) lineDisc);
                }
            }
            totalPrice += ci.getPrice() != null ? ci.getPrice() : 0;
            totalDiscountedPrice += ci.getDiscountedPrice() != null ? ci.getDiscountedPrice() : 0;
            totalItem += ci.getQuantity();
        }

        if (totalPrice > Integer.MAX_VALUE || totalDiscountedPrice > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Cart total exceeds maximum supported amount.");
        }

        cart.setTotalDiscountedPrice((int) totalDiscountedPrice);
        cart.setTotalItem(totalItem);
        cart.setTotalPrice(totalPrice);
        cart.setDiscount((int) Math.max(0L, totalPrice - totalDiscountedPrice));

        Cart savedCart = cartRepository.save(cart);

        return savedCart;
    }
    
}
