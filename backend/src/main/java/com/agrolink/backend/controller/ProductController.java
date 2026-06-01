package com.agrolink.backend.controller;

import com.agrolink.backend.dto.ProductDtos;
import com.agrolink.backend.model.UserAccount;
import com.agrolink.backend.model.UserRole;
import com.agrolink.backend.service.AuthContextService;
import com.agrolink.backend.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;
    private final AuthContextService authContextService;

    @GetMapping
    public List<ProductDtos.ProductResponse> getProducts() {
        return productService.getAllProducts();
    }

    @GetMapping("/{id}")
    public ProductDtos.ProductResponse getProduct(@PathVariable Long id) {
        return productService.getProduct(id);
    }

    @PostMapping
    public ProductDtos.ProductResponse createProduct(
            @RequestHeader("X-Auth-Token") String token,
            @Valid @RequestBody ProductDtos.CreateProductRequest request
    ) {
        UserAccount farmer = authContextService.requireRole(token, UserRole.FARMER);
        return productService.createProduct(farmer, request);
    }
}
