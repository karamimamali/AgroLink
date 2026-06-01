package com.agrolink.backend.repository;

import com.agrolink.backend.model.MarketplaceOrder;
import com.agrolink.backend.model.FarmerProfile;
import com.agrolink.backend.model.RestaurantProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MarketplaceOrderRepository extends JpaRepository<MarketplaceOrder, Long> {
    List<MarketplaceOrder> findByRestaurantOrderByCreatedAtDesc(RestaurantProfile restaurant);
    List<MarketplaceOrder> findByProduct_FarmerOrderByCreatedAtDesc(FarmerProfile farmer);
}
