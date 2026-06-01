package com.agrolink.backend.service;

import com.agrolink.backend.model.UserAccount;
import com.agrolink.backend.model.UserRole;
import com.agrolink.backend.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthContextService {

    private final TokenSessionService tokenSessionService;
    private final UserAccountRepository userAccountRepository;

    public UserAccount requireUser(String token) {
        Long userId = tokenSessionService.resolveUserId(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or missing token"));

        return userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found for token"));
    }

    public UserAccount requireRole(String token, UserRole expectedRole) {
        UserAccount user = requireUser(token);
        if (user.getRole() != expectedRole) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action requires role " + expectedRole);
        }
        return user;
    }
}
