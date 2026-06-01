package com.agrolink.backend.controller;

import com.agrolink.backend.dto.NotificationDto;
import com.agrolink.backend.service.AuthContextService;
import com.agrolink.backend.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final AuthContextService authContextService;
    private final NotificationService notificationService;

    @GetMapping("/my")
    public List<NotificationDto> myNotifications(@RequestHeader("X-Auth-Token") String token) {
        Long userId = authContextService.requireUser(token).getId();
        return notificationService.getUserNotifications(userId);
    }
}
