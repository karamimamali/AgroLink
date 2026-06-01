package com.agrolink.backend.controller;

import com.agrolink.backend.dto.AuthDtos;
import com.agrolink.backend.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register/farmer")
    public AuthDtos.AuthResponse registerFarmer(@Valid @RequestBody AuthDtos.FarmerRegisterRequest request) {
        return authService.registerFarmer(request);
    }

    @PostMapping("/register/restaurant")
    public AuthDtos.AuthResponse registerRestaurant(@Valid @RequestBody AuthDtos.RestaurantRegisterRequest request) {
        return authService.registerRestaurant(request);
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return authService.login(request);
    }
}
