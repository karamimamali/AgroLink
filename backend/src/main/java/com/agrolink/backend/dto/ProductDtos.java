package com.agrolink.backend.dto;

import com.agrolink.backend.model.ProductAvailability;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public class ProductDtos {

    public record CreateProductRequest(
            @NotBlank String name,
            @NotBlank String category,
            @NotNull ProductAvailability availability,
            @NotNull @DecimalMin("0.1") Double quantity,
            @NotNull @DecimalMin("0.1") Double minimumOrderAmount,
            @NotNull @DecimalMin("0.01") BigDecimal price,
            @NotBlank String description,
            String photoUrl,
            LocalDate expectedHarvestDate
    ) {
    }

    public record ProductResponse(
            Long id,
            String name,
            String category,
            ProductAvailability availability,
            Double quantity,
            Double minimumOrderAmount,
            BigDecimal farmerPrice,
            BigDecimal restaurantPrice,
            String description,
            String photoUrl,
            LocalDate expectedHarvestDate,
            FarmerSummary farmer
    ) {
    }

    public record FarmerSummary(
            Long farmerId,
            String fullName,
            String farmLocation,
            String phoneNumber,
            String voen,
            Double rating,
            String soilInformation,
            String certificates
    ) {
    }
}
