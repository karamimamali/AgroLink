package com.agrolink.backend.dto;

import java.time.LocalDateTime;

public record NotificationDto(
        Long id,
        String channel,
        String message,
        LocalDateTime createdAt
) {
}
