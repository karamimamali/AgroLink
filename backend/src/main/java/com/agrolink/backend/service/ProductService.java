package com.agrolink.backend.service;

import com.agrolink.backend.dto.ProductDtos;
import com.agrolink.backend.model.FarmerProfile;
import com.agrolink.backend.model.Product;
import com.agrolink.backend.model.UserAccount;
import com.agrolink.backend.model.UserRole;
import com.agrolink.backend.repository.FarmerProfileRepository;
import com.agrolink.backend.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final FarmerProfileRepository farmerProfileRepository;

    public ProductDtos.ProductResponse createProduct(UserAccount farmerUser, ProductDtos.CreateProductRequest request) {
        if (farmerUser.getRole() != UserRole.FARMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only farmers can create products");
        }

        if (request.availability() == com.agrolink.backend.model.ProductAvailability.UPCOMING_HARVEST && request.expectedHarvestDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected harvest date is required for upcoming harvest products");
        }

        FarmerProfile farmerProfile = farmerProfileRepository.findByUser(farmerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Farmer profile not found"));

        Product product = new Product();
        product.setFarmer(farmerProfile);
        product.setName(request.name());
        product.setCategory(request.category());
        product.setAvailability(request.availability());
        product.setQuantity(request.quantity());
        product.setMinimumOrderAmount(request.minimumOrderAmount());
        product.setPrice(request.price().setScale(2, RoundingMode.HALF_UP));
        product.setDescription(request.description());
        product.setPhotoUrl(request.photoUrl());
        product.setExpectedHarvestDate(request.expectedHarvestDate());

        Product saved = productRepository.save(product);
        return mapProduct(saved);
    }

    public List<ProductDtos.ProductResponse> getAllProducts() {
        return productRepository.findAll().stream().map(this::mapProduct).toList();
    }

    public ProductDtos.ProductResponse getProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        return mapProduct(product);
    }

    public Product getProductEntity(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
    }

    public ProductDtos.ProductResponse mapProduct(Product product) {
        ProductDtos.FarmerSummary farmerSummary = new ProductDtos.FarmerSummary(
                product.getFarmer().getId(),
                product.getFarmer().getName() + " " + product.getFarmer().getSurname(),
                product.getFarmer().getFarmLocation(),
                product.getFarmer().getPhoneNumber(),
                product.getFarmer().getVoen(),
                product.getFarmer().getRating(),
                product.getFarmer().getSoilInformation(),
                product.getFarmer().getCertificates()
        );

        return new ProductDtos.ProductResponse(
                product.getId(),
                product.getName(),
                product.getCategory(),
                product.getAvailability(),
                product.getQuantity(),
                product.getMinimumOrderAmount(),
                product.getPrice(),
                product.getPrice().multiply(java.math.BigDecimal.valueOf(1.15)).setScale(2, RoundingMode.HALF_UP),
                product.getDescription(),
                product.getPhotoUrl(),
                product.getExpectedHarvestDate(),
                farmerSummary
        );
    }
}
