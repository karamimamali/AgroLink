package com.agrolink.backend.repository;

import com.agrolink.backend.model.RestaurantProfile;
import com.agrolink.backend.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RestaurantProfileRepository extends JpaRepository<RestaurantProfile, Long> {
    Optional<RestaurantProfile> findByUser(UserAccount user);
}
