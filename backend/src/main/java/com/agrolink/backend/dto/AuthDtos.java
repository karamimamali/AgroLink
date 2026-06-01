package com.agrolink.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public class AuthDtos {

    public record FarmerRegisterRequest(
            @Email @NotBlank String email,
            @NotBlank String password,
            @NotBlank String phone,
            @NotBlank String voen,
            @NotBlank String name,
            @NotBlank String surname,
            @NotBlank String farmLocation,
            @NotBlank String soilInformation,
            String certificates
    ) {
    }

    public record RestaurantRegisterRequest(
            @Email @NotBlank String email,
            @NotBlank String password,
            @NotBlank String phone,
            @NotBlank String businessName,
            @NotBlank String contactName,
            @NotBlank String location
    ) {
    }

    public record LoginRequest(
            @Email @NotBlank String email,
            @NotBlank String password
    ) {
    }

    public record AuthResponse(
            String token,
            Long userId,
            String role,
            String fullName,
            String email
    ) {
    }
}
