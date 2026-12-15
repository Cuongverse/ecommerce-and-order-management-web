package com.it3180hust.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.it3180hust.exception.CartItemException;
import com.it3180hust.exception.UserException;
import com.it3180hust.model.Cart;
import com.it3180hust.model.CartItem;
import com.it3180hust.model.Product;
import com.it3180hust.model.User;
import com.it3180hust.repository.CartItemRepository;

@Service 
public class CartItemServiceImplementation implements CartItemService {

    private CartItemRepository cartItemRepository;
    private UserService userService;
    

    public CartItemServiceImplementation(CartItemRepository cartItemRepository,
            UserService userService) {
        this.cartItemRepository = cartItemRepository;
        this.userService = userService;
    }

    private int safeMultiplyPrice(int unitPrice, int quantity) throws CartItemException {
        long total = (long) unitPrice * quantity;
        if (total > Integer.MAX_VALUE || total < 0) {
            throw new CartItemException("Cart item total exceeds maximum supported amount.");
        }
        return (int) total;
    }

    @Override
    @Transactional
    public CartItem createCartItem(CartItem cartItems) {
        int quantity = cartItems.getQuantity() > 0 ? cartItems.getQuantity() : 1;
        cartItems.setQuantity(quantity);
        Product product = cartItems.getProduct();
        String size = cartItems.getSize();
        cartItems.setSku(product.findSkuBySize(size));
        long totalBase = (long) product.getUnitPriceForSize(size) * quantity;
        long totalDisc = (long) product.getUnitDiscountedPriceForSize(size) * quantity;
        if (totalBase > Integer.MAX_VALUE || totalDisc > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Cart item total exceeds maximum supported amount.");
        }
        cartItems.setPrice((int) totalBase);
        cartItems.setDiscountedPrice((int) totalDisc);

        CartItem createdCartItem = cartItemRepository.save(cartItems);
        return createdCartItem;
    }

    @Override
    @Transactional
    public CartItem updateCartItem(Long userId, Long id, CartItem cartItems) throws CartItemException, UserException {
        CartItem item = findCartItemById(id);

        if (cartItems.getQuantity() <= 0) {
            throw new CartItemException("Quantity must be at least 1.");
        }

        // check if the userID matches the userId from the item
        if (item.getUserId() != null && item.getUserId().equals(userId)){
            String size = (cartItems.getSize() != null && !cartItems.getSize().isBlank())
                    ? cartItems.getSize()
                    : item.getSize();
            Product product = item.getProduct();
            item.setQuantity(cartItems.getQuantity());
            item.setSize(size);
            item.setSku(product.findSkuBySize(size));
            item.setPrice(safeMultiplyPrice(product.getUnitPriceForSize(size), item.getQuantity()));
            item.setDiscountedPrice(safeMultiplyPrice(product.getUnitDiscountedPriceForSize(size), item.getQuantity()));
        }
        else{
            throw new UserException("You can't update another user's cart item");
        }

        CartItem createdCartItem = cartItemRepository.save(item);
        return createdCartItem;
    }

    @Override
    public CartItem isCartItemExist(Cart cart, Product product, String size, Long userId) {
        CartItem cartItem = cartItemRepository.isCartItemExist(cart, product, size, userId);
        return cartItem;
    }

    @Override
    @Transactional
    public void removeCartItem(Long userId, Long cartItemId) throws CartItemException, UserException {
        CartItem cartItem = findCartItemById(cartItemId);

        if (cartItem.getUserId() != null && cartItem.getUserId().equals(userId)){
            cartItemRepository.deleteById(cartItemId);
        }
        else throw new UserException("Removing Error");
    }

    @Override
    public CartItem findCartItemById(Long cartItemId) throws CartItemException {
        Optional<CartItem> ci = cartItemRepository.findById(cartItemId);

        if (ci.isPresent()){
            return ci.get();
        }
    
        throw new CartItemException("Cart Item Not Found With ID - " + cartItemId);
    }
    
}
