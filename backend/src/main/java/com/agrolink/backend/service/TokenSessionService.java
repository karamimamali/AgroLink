package com.agrolink.backend.service;

import com.agrolink.backend.model.UserAccount;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TokenSessionService {

    private final Map<String, Long> tokenToUser = new ConcurrentHashMap<>();

    public String createToken(UserAccount user) {
        String token = UUID.randomUUID().toString();
        tokenToUser.put(token, user.getId());
        return token;
    }

    public Optional<Long> resolveUserId(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(tokenToUser.get(token));
    }
}
