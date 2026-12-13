package com.assu.server.domain.notification.service;

import com.assu.server.domain.notification.entity.enums.NotificationType;
import com.assu.server.infra.firebase.FcmClient.PushTier;

final class NotificationPushTiers {

    private NotificationPushTiers() {}

    static PushTier of(String type) {
        NotificationType notificationType;
        try {
            notificationType = NotificationType.valueOf(type);
        } catch (IllegalArgumentException | NullPointerException e) {
            return PushTier.NORMAL;
        }
        return switch (notificationType) {
            case CHAT, ORDER -> PushTier.URGENT;
            case BACKOFFICE, RECOMMENDATION -> PushTier.MARKETING;
            default -> PushTier.NORMAL;
        };
    }
}
