package com.agrolink.backend.config;

import com.agrolink.backend.model.*;
import com.agrolink.backend.repository.FarmerProfileRepository;
import com.agrolink.backend.repository.ProductRepository;
import com.agrolink.backend.repository.RestaurantProfileRepository;
import com.agrolink.backend.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDate;

@Configuration
@RequiredArgsConstructor
public class DataSeeder {

    @Bean
    CommandLineRunner seedData(
            UserAccountRepository userAccountRepository,
            FarmerProfileRepository farmerProfileRepository,
            RestaurantProfileRepository restaurantProfileRepository,
            ProductRepository productRepository
    ) {
        return args -> {
            if (userAccountRepository.count() > 0) {
                return;
            }

            UserAccount farmerUser = new UserAccount();
            farmerUser.setEmail("farmer@agrolink.io");
            farmerUser.setPassword("demo123");
            farmerUser.setPhone("+994501112233");
            farmerUser.setRole(UserRole.FARMER);
            farmerUser.setFullName("Rasim Aliyev");
            farmerUser = userAccountRepository.save(farmerUser);

            FarmerProfile farmer = new FarmerProfile();
            farmer.setUser(farmerUser);
            farmer.setVoen("1801234561");
            farmer.setName("Rasim");
            farmer.setSurname("Aliyev");
            farmer.setPhoneNumber("+994501112233");
            farmer.setFarmLocation("Quba, Azerbaijan");
            farmer.setSoilInformation("Loamy soil, pH 6.5, organic nutrition plan");
            farmer.setCertificates("Organic Farming Cert 2025, Pesticide-Safe Produce Cert");
            farmer.setRating(4.8);
            farmer = farmerProfileRepository.save(farmer);

            UserAccount restaurantUser = new UserAccount();
            restaurantUser.setEmail("restaurant@agrolink.io");
            restaurantUser.setPassword("demo123");
            restaurantUser.setPhone("+994507778899");
            restaurantUser.setRole(UserRole.RESTAURANT);
            restaurantUser.setFullName("Nigar Mammadova");
            restaurantUser = userAccountRepository.save(restaurantUser);

            RestaurantProfile restaurant = new RestaurantProfile();
            restaurant.setUser(restaurantUser);
            restaurant.setBusinessName("Baku Flame Bistro");
            restaurant.setContactName("Nigar Mammadova");
            restaurant.setPhoneNumber("+994507778899");
            restaurant.setLocation("Baku City Center");
            restaurantProfileRepository.save(restaurant);

            Product tomatoes = new Product();
            tomatoes.setFarmer(farmer);
            tomatoes.setName("Organic Tomatoes");
            tomatoes.setCategory("Vegetables");
            tomatoes.setAvailability(ProductAvailability.AVAILABLE_NOW);
            tomatoes.setQuantity(550.0);
            tomatoes.setMinimumOrderAmount(15.0);
            tomatoes.setPrice(BigDecimal.valueOf(2.4));
            tomatoes.setDescription("Fresh harvested organic tomatoes. Bright flavor, ideal for salads and sauces.");
            tomatoes.setPhotoUrl("https://images.unsplash.com/photo-1592841200221-a6898f307baa?w=1200");
            productRepository.save(tomatoes);

            Product potatoes = new Product();
            potatoes.setFarmer(farmer);
            potatoes.setName("New Season Potatoes");
            potatoes.setCategory("Root Vegetables");
            potatoes.setAvailability(ProductAvailability.UPCOMING_HARVEST);
            potatoes.setQuantity(1200.0);
            potatoes.setMinimumOrderAmount(50.0);
            potatoes.setPrice(BigDecimal.valueOf(1.3));
            potatoes.setDescription("Upcoming harvest of medium-size potatoes grown with low-irrigation methods.");
            potatoes.setPhotoUrl("https://images.unsplash.com/photo-1518977676601-b53f82aba655?w=1200");
            potatoes.setExpectedHarvestDate(LocalDate.now().plusDays(20));
            productRepository.save(potatoes);
        };
    }
}
