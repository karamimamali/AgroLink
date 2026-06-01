package com.agrolink.backend.repository;

import com.agrolink.backend.model.FarmerProfile;
import com.agrolink.backend.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FarmerProfileRepository extends JpaRepository<FarmerProfile, Long> {
    Optional<FarmerProfile> findByUser(UserAccount user);
}
