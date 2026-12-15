package com.it3180hust.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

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

    @Override
    public CartItem createCartItem(CartItem cartItems) {
        int quantity = cartItems.getQuantity() > 0 ? cartItems.getQuantity() : 1;
        cartItems.setQuantity(quantity);
        Product product = cartItems.getProduct();
        String size = cartItems.getSize();
        cartItems.setPrice(product.getUnitPriceForSize(size) * quantity);
        cartItems.setDiscountedPrice(product.getUnitDiscountedPriceForSize(size) * quantity);

        CartItem createdCartItem = cartItemRepository.save(cartItems);
        return createdCartItem;
    }

    @Override
    public CartItem updateCartItem(Long userId, Long id, CartItem cartItems) throws CartItemException, UserException {
        CartItem item = findCartItemById(id);
        
        // check if the userID matches the userId from the item
        if (item.getUserId().equals(userId)){
            String size = (cartItems.getSize() != null && !cartItems.getSize().isBlank())
                    ? cartItems.getSize()
                    : item.getSize();
            item.setQuantity(cartItems.getQuantity());
            item.setSize(size);
            item.setPrice(item.getQuantity() * item.getProduct().getUnitPriceForSize(size));
            item.setDiscountedPrice(item.getQuantity() * item.getProduct().getUnitDiscountedPriceForSize(size));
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
    public void removeCartItem(Long userId, Long cartItemId) throws CartItemException, UserException {
        CartItem cartItem = findCartItemById(cartItemId);

        User user = userService.findUserById(cartItem.getUserId());

        User reqUser = userService.findUserById(userId);

        if (user.getId().equals(reqUser.getId())){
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
