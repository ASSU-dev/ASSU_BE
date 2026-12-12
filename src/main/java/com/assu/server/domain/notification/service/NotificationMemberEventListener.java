package com.assu.server.domain.notification.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.notification.repository.NotificationOutboxRepository;
import com.assu.server.domain.notification.repository.NotificationRepository;
import com.assu.server.domain.notification.repository.NotificationSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class NotificationMemberEventListener {

    private final NotificationOutboxRepository notificationOutboxRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationSettingRepository notificationSettingRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteNotifications(MemberHardDeletionEvent event) {
        notificationOutboxRepository.deleteAllByReceiverId(event.memberId());
        notificationRepository.deleteAllByReceiverId(event.memberId());
        notificationSettingRepository.deleteAllByMemberId(event.memberId());
    }
}
