package com.agrolink.backend.service;

import com.agrolink.backend.dto.OrderDtos;
import com.agrolink.backend.model.*;
import com.agrolink.backend.repository.FarmerProfileRepository;
import com.agrolink.backend.repository.MarketplaceOrderRepository;
import com.agrolink.backend.repository.RestaurantProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final ProductService productService;
    private final PricingService pricingService;
    private final RestaurantProfileRepository restaurantProfileRepository;
    private final MarketplaceOrderRepository marketplaceOrderRepository;
    private final FarmerProfileRepository farmerProfileRepository;
    private final NotificationService notificationService;

    public OrderDtos.PricePreviewResponse previewPrice(OrderDtos.PricePreviewRequest request) {
        Product product = productService.getProductEntity(request.productId());
        validateQuantity(product, request.quantity());
        return pricingService.preview(product, request.quantity(), request.deliveryChoice());
    }

    @Transactional
    public OrderDtos.OrderResponse placeOrder(UserAccount restaurantUser, OrderDtos.PlaceOrderRequest request) {
        if (restaurantUser.getRole() != UserRole.RESTAURANT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only restaurants can place orders");
        }

        Product product = productService.getProductEntity(request.productId());
        validateQuantity(product, request.quantity());

        RestaurantProfile restaurant = restaurantProfileRepository.findByUser(restaurantUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Restaurant profile not found"));

        OrderDtos.PricePreviewResponse price = pricingService.preview(product, request.quantity(), request.deliveryChoice());

        MarketplaceOrder order = new MarketplaceOrder();
        order.setRestaurant(restaurant);
        order.setProduct(product);
        order.setQuantity(request.quantity());
        order.setDeliveryChoice(request.deliveryChoice());
        order.setFarmerUnitPrice(price.farmerUnitPrice());
        order.setCommissionUnitPrice(price.commissionUnitPrice());
        order.setLogisticsUnitPrice(price.logisticsUnitPrice());
        order.setFinalUnitPrice(price.finalUnitPrice());
        order.setTotalPrice(price.totalPrice());

        MarketplaceOrder saved = marketplaceOrderRepository.save(order);

        return toResponse(saved);
    }

    @Transactional
    public OrderDtos.OrderResponse payOrder(UserAccount restaurantUser, Long orderId) {
        MarketplaceOrder order = marketplaceOrderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        if (!order.getRestaurant().getUser().getId().equals(restaurantUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Order belongs to another restaurant");
        }

        order.setStatus(OrderStatus.PAID);
        order.setUpdatedAt(LocalDateTime.now());

        UserAccount farmerUser = order.getProduct().getFarmer().getUser();
        String paymentMessage = "Order #" + order.getId() + " was paid. Please prepare product for pickup.";
        notificationService.createInAppNotification(farmerUser.getId(), paymentMessage);
        notificationService.sendSmsNotification(farmerUser.getId(), paymentMessage);

        return toResponse(order);
    }

    @Transactional
    public OrderDtos.OrderResponse markReady(UserAccount farmerUser, Long orderId) {
        if (farmerUser.getRole() != UserRole.FARMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only farmers can mark ready");
        }

        MarketplaceOrder order = marketplaceOrderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        if (!order.getProduct().getFarmer().getUser().getId().equals(farmerUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Order belongs to another farmer");
        }

        order.setStatus(OrderStatus.READY_FOR_PICKUP);
        order.setUpdatedAt(LocalDateTime.now());

        if (order.getDeliveryChoice() == DeliveryChoice.PARTNER_LOGISTICS) {
            notificationService.notifyLogisticsPartner("Order #" + order.getId() + " ready for pickup from farmer");
        }

        notificationService.createInAppNotification(
                order.getRestaurant().getUser().getId(),
                "Order #" + order.getId() + " is ready for pickup."
        );

        return toResponse(order);
    }

    @Transactional
    public OrderDtos.OrderResponse markInDelivery(UserAccount farmerUser, Long orderId) {
        if (farmerUser.getRole() != UserRole.FARMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only farmers can update delivery status");
        }
        MarketplaceOrder order = marketplaceOrderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.getProduct().getFarmer().getUser().getId().equals(farmerUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Order belongs to another farmer");
        }
        order.setStatus(OrderStatus.IN_DELIVERY);
        order.setUpdatedAt(LocalDateTime.now());
        notificationService.createInAppNotification(
                order.getRestaurant().getUser().getId(),
                "Order #" + order.getId() + " is on its way!");
        return toResponse(order);
    }

    @Transactional
    public OrderDtos.OrderResponse markDelivered(UserAccount farmerUser, Long orderId) {
        if (farmerUser.getRole() != UserRole.FARMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only farmers can mark delivered");
        }
        MarketplaceOrder order = marketplaceOrderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.getProduct().getFarmer().getUser().getId().equals(farmerUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Order belongs to another farmer");
        }
        order.setStatus(OrderStatus.DELIVERED);
        order.setUpdatedAt(LocalDateTime.now());
        notificationService.createInAppNotification(
                order.getRestaurant().getUser().getId(),
                "Order #" + order.getId() + " has been delivered. Thank you!");
        return toResponse(order);
    }

    public List<OrderDtos.OrderResponse> listRestaurantOrders(UserAccount restaurantUser) {
        if (restaurantUser.getRole() != UserRole.RESTAURANT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only restaurants can view their orders");
        }

        RestaurantProfile restaurant = restaurantProfileRepository.findByUser(restaurantUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Restaurant profile not found"));

        return marketplaceOrderRepository.findByRestaurantOrderByCreatedAtDesc(restaurant).stream()
                .map(this::toResponse)
                .toList();
    }

    public List<OrderDtos.OrderResponse> listFarmerOrders(UserAccount farmerUser) {
        if (farmerUser.getRole() != UserRole.FARMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only farmers can view farmer orders");
        }

        FarmerProfile farmer = farmerProfileRepository.findByUser(farmerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Farmer profile not found"));

        return marketplaceOrderRepository.findByProduct_FarmerOrderByCreatedAtDesc(farmer).stream()
                .map(this::toResponse)
                .toList();
    }

    private void validateQuantity(Product product, Double quantity) {
        if (quantity < product.getMinimumOrderAmount()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Quantity should be at least " + product.getMinimumOrderAmount());
        }

        if (quantity > product.getQuantity()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Quantity exceeds available amount");
        }
    }

    private OrderDtos.OrderResponse toResponse(MarketplaceOrder order) {
        return new OrderDtos.OrderResponse(
                order.getId(),
                order.getProduct().getId(),
                order.getProduct().getName(),
                order.getQuantity(),
                order.getDeliveryChoice(),
                order.getFinalUnitPrice(),
                order.getTotalPrice(),
                order.getStatus(),
                order.getProduct().getFarmer().getPhoneNumber()
        );
    }
}
