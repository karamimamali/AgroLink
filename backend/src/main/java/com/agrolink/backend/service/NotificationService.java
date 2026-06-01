package com.agrolink.backend.service;

import com.agrolink.backend.dto.NotificationDto;
import com.agrolink.backend.model.Notification;
import com.agrolink.backend.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public void createInAppNotification(Long userId, String message) {
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setChannel("IN_APP");
        notification.setMessage(message);
        notificationRepository.save(notification);
    }

    public void sendSmsNotification(Long userId, String message) {
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setChannel("SMS");
        notification.setMessage("SMS stub: " + message);
        notificationRepository.save(notification);
    }

    public void notifyLogisticsPartner(String message) {
        Notification notification = new Notification();
        notification.setUserId(0L);
        notification.setChannel("LOGISTICS_WEBHOOK");
        notification.setMessage("Logistics stub: " + message);
        notificationRepository.save(notification);
    }

    public List<NotificationDto> getUserNotifications(Long userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(n -> new NotificationDto(n.getId(), n.getChannel(), n.getMessage(), n.getCreatedAt()))
                .toList();
    }
}
