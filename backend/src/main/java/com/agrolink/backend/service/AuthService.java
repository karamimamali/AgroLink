package com.agrolink.backend.service;

import com.agrolink.backend.dto.AuthDtos;
import com.agrolink.backend.model.FarmerProfile;
import com.agrolink.backend.model.RestaurantProfile;
import com.agrolink.backend.model.UserAccount;
import com.agrolink.backend.model.UserRole;
import com.agrolink.backend.repository.FarmerProfileRepository;
import com.agrolink.backend.repository.RestaurantProfileRepository;
import com.agrolink.backend.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final FarmerProfileRepository farmerProfileRepository;
    private final RestaurantProfileRepository restaurantProfileRepository;
    private final TokenSessionService tokenSessionService;

    public AuthDtos.AuthResponse registerFarmer(AuthDtos.FarmerRegisterRequest request) {
        if (userAccountRepository.findByEmail(request.email()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        UserAccount user = new UserAccount();
        user.setEmail(request.email());
        user.setPassword(request.password());
        user.setPhone(request.phone());
        user.setRole(UserRole.FARMER);
        user.setFullName(request.name() + " " + request.surname());
        UserAccount savedUser = userAccountRepository.save(user);

        FarmerProfile profile = new FarmerProfile();
        profile.setUser(savedUser);
        profile.setVoen(request.voen());
        profile.setName(request.name());
        profile.setSurname(request.surname());
        profile.setPhoneNumber(request.phone());
        profile.setFarmLocation(request.farmLocation());
        profile.setSoilInformation(request.soilInformation());
        profile.setCertificates(request.certificates());
        farmerProfileRepository.save(profile);

        String token = tokenSessionService.createToken(savedUser);
        return new AuthDtos.AuthResponse(token, savedUser.getId(), savedUser.getRole().name(), savedUser.getFullName(), savedUser.getEmail());
    }

    public AuthDtos.AuthResponse registerRestaurant(AuthDtos.RestaurantRegisterRequest request) {
        if (userAccountRepository.findByEmail(request.email()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        UserAccount user = new UserAccount();
        user.setEmail(request.email());
        user.setPassword(request.password());
        user.setPhone(request.phone());
        user.setRole(UserRole.RESTAURANT);
        user.setFullName(request.contactName());
        UserAccount savedUser = userAccountRepository.save(user);

        RestaurantProfile profile = new RestaurantProfile();
        profile.setUser(savedUser);
        profile.setBusinessName(request.businessName());
        profile.setContactName(request.contactName());
        profile.setPhoneNumber(request.phone());
        profile.setLocation(request.location());
        restaurantProfileRepository.save(profile);

        String token = tokenSessionService.createToken(savedUser);
        return new AuthDtos.AuthResponse(token, savedUser.getId(), savedUser.getRole().name(), savedUser.getFullName(), savedUser.getEmail());
    }

    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        UserAccount user = userAccountRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        if (!user.getPassword().equals(request.password())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        String token = tokenSessionService.createToken(user);
        return new AuthDtos.AuthResponse(token, user.getId(), user.getRole().name(), user.getFullName(), user.getEmail());
    }
}
