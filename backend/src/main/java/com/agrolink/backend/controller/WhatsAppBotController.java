package com.agrolink.backend.controller;

import com.agrolink.backend.dto.ProductDtos;
import com.agrolink.backend.model.UserAccount;
import com.agrolink.backend.model.UserRole;
import com.agrolink.backend.service.AuthContextService;
import com.agrolink.backend.service.ProductService;
import com.agrolink.backend.service.WhatsAppBotService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/chatbot/whatsapp")
@RequiredArgsConstructor
public class WhatsAppBotController {

    private final WhatsAppBotService whatsAppBotService;
    private final AuthContextService authContextService;
    private final ProductService productService;

    @PostMapping("/simulate")
    public ProductDtos.ProductResponse simulate(
            @RequestHeader("X-Auth-Token") String token,
            @RequestBody Map<String, String> payload
    ) {
        UserAccount farmer = authContextService.requireRole(token, UserRole.FARMER);
        String message = payload.getOrDefault("message", "No message provided");
        ProductDtos.CreateProductRequest listing = whatsAppBotService.buildListingFromMessage(message);
        return productService.createProduct(farmer, listing);
    }
}
