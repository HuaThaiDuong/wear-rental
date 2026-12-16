package com.rentwear.rental.cart;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.rental.cart.dto.AddCartItemRequest;
import com.rentwear.rental.cart.dto.CartDto;
import com.rentwear.rental.cart.dto.CartItemDto;
import com.rentwear.rental.cart.dto.UpdateCartItemRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Giỏ thuê của khách (contract 6). Chỉ CUSTOMER, do luật /api/me/cart trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/cart")
@RequiredArgsConstructor
public class CartController {
    private final CartService cartService;

    @GetMapping
    public CartDto get(@AuthenticationPrincipal Jwt jwt) {
        return cartService.get(userId(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CartItemDto add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddCartItemRequest req) {
        return cartService.add(userId(jwt), req);
    }

    @PatchMapping("/{id}")
    public CartItemDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody UpdateCartItemRequest req) {
        return cartService.update(userId(jwt), id, req.quantity());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        cartService.delete(userId(jwt), id);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
