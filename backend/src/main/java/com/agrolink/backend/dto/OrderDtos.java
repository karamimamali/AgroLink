package com.agrolink.backend.dto;

import com.agrolink.backend.model.DeliveryChoice;
import com.agrolink.backend.model.OrderStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class OrderDtos {

    public record PricePreviewRequest(
            @NotNull Long productId,
            @NotNull @DecimalMin("0.1") Double quantity,
            @NotNull DeliveryChoice deliveryChoice
    ) {
    }

    public record PricePreviewResponse(
            Long productId,
            Double quantity,
            DeliveryChoice deliveryChoice,
            BigDecimal farmerUnitPrice,
            BigDecimal commissionUnitPrice,
            BigDecimal logisticsUnitPrice,
            BigDecimal finalUnitPrice,
            BigDecimal totalPrice
    ) {
    }

    public record PlaceOrderRequest(
            @NotNull Long productId,
            @NotNull @DecimalMin("0.1") Double quantity,
            @NotNull DeliveryChoice deliveryChoice
    ) {
    }

    public record OrderResponse(
            Long orderId,
            Long productId,
            String productName,
            Double quantity,
            DeliveryChoice deliveryChoice,
            BigDecimal finalUnitPrice,
            BigDecimal totalPrice,
            OrderStatus status,
            String farmerPhone
    ) {
    }
}
