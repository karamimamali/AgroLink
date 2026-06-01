package com.agrolink.backend.service;

import com.agrolink.backend.dto.ProductDtos;
import com.agrolink.backend.model.ProductAvailability;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Locale;

@Service
public class WhatsAppBotService {

    public ProductDtos.CreateProductRequest buildListingFromMessage(String message) {
        String lower = message.toLowerCase(Locale.ROOT);

        ProductAvailability availability = lower.contains("upcoming") || lower.contains("harvest")
                ? ProductAvailability.UPCOMING_HARVEST
                : ProductAvailability.AVAILABLE_NOW;

        LocalDate harvestDate = availability == ProductAvailability.UPCOMING_HARVEST
                ? LocalDate.now().plusDays(30)
                : null;

        return new ProductDtos.CreateProductRequest(
                "WhatsApp Assisted Listing",
                "Mixed Produce",
                availability,
                300.0,
                20.0,
                java.math.BigDecimal.valueOf(2.5),
                "Auto-generated from WhatsApp chat: " + message,
                "https://images.unsplash.com/photo-1542838132-92c53300491e?w=1200",
                harvestDate
        );
    }
}
