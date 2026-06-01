package com.agrolink.backend.controller;

import com.agrolink.backend.dto.OrderDtos;
import com.agrolink.backend.model.UserAccount;
import com.agrolink.backend.model.UserRole;
import com.agrolink.backend.service.AuthContextService;
import com.agrolink.backend.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final AuthContextService authContextService;

    @PostMapping("/preview")
    public OrderDtos.PricePreviewResponse previewPrice(@Valid @RequestBody OrderDtos.PricePreviewRequest request) {
        return orderService.previewPrice(request);
    }

    @PostMapping
    public OrderDtos.OrderResponse placeOrder(
            @RequestHeader("X-Auth-Token") String token,
            @Valid @RequestBody OrderDtos.PlaceOrderRequest request
    ) {
        UserAccount restaurant = authContextService.requireRole(token, UserRole.RESTAURANT);
        return orderService.placeOrder(restaurant, request);
    }

    @PostMapping("/{orderId}/pay")
    public OrderDtos.OrderResponse payOrder(
            @RequestHeader("X-Auth-Token") String token,
            @PathVariable Long orderId
    ) {
        UserAccount restaurant = authContextService.requireRole(token, UserRole.RESTAURANT);
        return orderService.payOrder(restaurant, orderId);
    }

    @PostMapping("/{orderId}/ready")
    public OrderDtos.OrderResponse markReady(
            @RequestHeader("X-Auth-Token") String token,
            @PathVariable Long orderId
    ) {
        UserAccount farmer = authContextService.requireRole(token, UserRole.FARMER);
        return orderService.markReady(farmer, orderId);
    }

    @PostMapping("/{orderId}/in-delivery")
    public OrderDtos.OrderResponse markInDelivery(
            @RequestHeader("X-Auth-Token") String token,
            @PathVariable Long orderId
    ) {
        UserAccount farmer = authContextService.requireRole(token, UserRole.FARMER);
        return orderService.markInDelivery(farmer, orderId);
    }

    @PostMapping("/{orderId}/delivered")
    public OrderDtos.OrderResponse markDelivered(
            @RequestHeader("X-Auth-Token") String token,
            @PathVariable Long orderId
    ) {
        UserAccount farmer = authContextService.requireRole(token, UserRole.FARMER);
        return orderService.markDelivered(farmer, orderId);
    }

    @GetMapping("/my")
    public List<OrderDtos.OrderResponse> myOrders(@RequestHeader("X-Auth-Token") String token) {
        UserAccount restaurant = authContextService.requireRole(token, UserRole.RESTAURANT);
        return orderService.listRestaurantOrders(restaurant);
    }

    @GetMapping("/farmer")
    public List<OrderDtos.OrderResponse> farmerOrders(@RequestHeader("X-Auth-Token") String token) {
        UserAccount farmer = authContextService.requireRole(token, UserRole.FARMER);
        return orderService.listFarmerOrders(farmer);
    }
}
