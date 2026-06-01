package com.agrolink.backend.service;

import com.agrolink.backend.dto.OrderDtos;
import com.agrolink.backend.model.DeliveryChoice;
import com.agrolink.backend.model.Product;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class PricingService {

    @Value("${app.commission-rate}")
    private BigDecimal commissionRate;

    @Value("${app.default-logistics-fee-per-kg}")
    private BigDecimal defaultLogisticsFeePerKg;

    public OrderDtos.PricePreviewResponse preview(Product product, Double quantity, DeliveryChoice deliveryChoice) {
        BigDecimal farmerUnitPrice = product.getPrice().setScale(2, RoundingMode.HALF_UP);
        BigDecimal commissionUnit = farmerUnitPrice.multiply(commissionRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal logisticsUnit = deliveryChoice == DeliveryChoice.PARTNER_LOGISTICS
                ? defaultLogisticsFeePerKg.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        BigDecimal finalUnit = farmerUnitPrice.add(commissionUnit).add(logisticsUnit).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = finalUnit.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);

        return new OrderDtos.PricePreviewResponse(
                product.getId(),
                quantity,
                deliveryChoice,
                farmerUnitPrice,
                commissionUnit,
                logisticsUnit,
                finalUnit,
                total
        );
    }
}
