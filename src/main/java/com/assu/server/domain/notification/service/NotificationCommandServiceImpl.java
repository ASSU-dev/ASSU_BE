package com.assu.server.domain.notification.service;

import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.notification.entity.Notification;
import com.assu.server.domain.notification.entity.NotificationOutbox;
import com.assu.server.domain.notification.entity.NotificationSetting;
import com.assu.server.domain.notification.entity.OutboxCreatedEvent;
import com.assu.server.domain.notification.entity.enums.DeeplinkRoute;
import com.assu.server.domain.notification.entity.enums.NotificationType;
import com.assu.server.domain.notification.repository.NotificationOutboxRepository;
import com.assu.server.domain.notification.repository.NotificationRepository;
import com.assu.server.domain.notification.repository.NotificationSettingRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class NotificationCommandServiceImpl implements NotificationCommandService {
    private final NotificationRepository notificationRepository;
    private final NotificationOutboxRepository outboxRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final MemberRepository memberRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Override
    public Notification createAndQueue(Long receiverId, NotificationType type, Long refId, Map<String, Object> ctx) {
        Member member = memberRepository
                .findMemberById(receiverId)
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));

        Notification notification = createNotification(member, type, refId, ctx);
        notificationRepository.save(notification);

        // Outbox 생성
        NotificationOutbox outbox = NotificationOutbox.pending(notification);
        outboxRepository.save(outbox);

        // 이벤트 발행
        OutboxCreatedEvent event = new OutboxCreatedEvent(
                outbox.getId(),
                member.getId(),
                notification.getTitle(),
                notification.getMessagePreview(),
                type.name(),
                refId,
                notification.getDeeplink(),
                notification.getId());
        eventPublisher.publishEvent(event);

        return notification;
    }

    @Override
    public void markRead(Long notificationId, Long currentMemberId) {
        Notification n = notificationRepository
                .findById(notificationId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NOTIFICATION_NOT_FOUND));

        if (!n.getReceiver().getId().equals(currentMemberId)) {
            throw new DatabaseException(ErrorStatus.NOTIFICATION_ACCESS_DENIED);
        }
        n.markRead();
    }

    @Override
    public Map<String, Boolean> toggle(Long memberId, NotificationType type) {
        Member member = memberRepository
                .findMemberById(memberId)
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));

        if (type == NotificationType.PARTNER_ALL) {
            // toggleSingle이 반전 후 새 값을 반환하므로, 그 값으로 하위 타입도 동일하게 설정
            boolean newValue = toggleSingle(member, NotificationType.PARTNER_ALL);
            setSingle(member, NotificationType.CHAT, newValue);
            setSingle(member, NotificationType.ORDER, newValue);
        } else if (type == NotificationType.ADMIN_ALL) {
            boolean newValue = toggleSingle(member, NotificationType.ADMIN_ALL);
            setSingle(member, NotificationType.CHAT, newValue);
            setSingle(member, NotificationType.PARTNER_SUGGESTION, newValue);
            setSingle(member, NotificationType.PARTNER_PROPOSAL, newValue);
        } else {
            toggleSingle(member, type);
        }

        return buildToggleResult(memberId, member.getRole());
    }

    protected void sendIfEnabled(Long receiverId, NotificationType type, Long refId, Map<String, Object> ctx) {
        if (isEnabled(receiverId, type)) {
            createAndQueue(receiverId, type, refId, ctx);
        } else {
            Member member = memberRepository
                    .findMemberById(receiverId)
                    .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));
            notificationRepository.save(createNotification(member, type, refId, ctx));
        }
    }

    // 간단한 전송 메서드들
    @Override
    public void sendChat(Long receiverId, Long roomId, String senderName, String message) {
        sendIfEnabled(receiverId, NotificationType.CHAT, roomId, Map.of("senderName", senderName, "message", message));
    }

    @Override
    public void sendOrder(Long receiverId, Long orderId, String tableNum, String paperContent) {
        sendIfEnabled(
                receiverId,
                NotificationType.ORDER,
                orderId,
                Map.of("table_num", tableNum, "paper_content", paperContent));
    }

    @Override
    public void sendPartnerSuggestion(Long receiverId, Long suggestionId) {
        sendIfEnabled(receiverId, NotificationType.PARTNER_SUGGESTION, suggestionId, Map.of());
    }

    @Override
    public void sendPartnerProposal(Long receiverId, Long proposalId, String partnerName) {
        sendIfEnabled(receiverId, NotificationType.PARTNER_PROPOSAL, proposalId, Map.of("partner_name", partnerName));
    }

    @Override
    public void sendStamp(Long receiverId) {
        sendIfEnabled(receiverId, NotificationType.STAMP, null, Map.of());
    }

    // 대상 조회 후 저장 전까지 동의를 철회하거나 알림을 끌 수 있어 저장 직전에 다시 확인한다
    @Override
    public boolean sendRecommendation(Long receiverId, Long storeId, String title, String body) {
        Member member = memberRepository
                .findMemberById(receiverId)
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));
        if (!Boolean.TRUE.equals(member.getIsMarketingTermAgreed())
                || !isEnabled(receiverId, NotificationType.RECOMMENDATION)) {
            return false;
        }
        createAndQueue(receiverId, NotificationType.RECOMMENDATION, storeId, Map.of("title", title, "body", body));
        return true;
    }

    // Helper methods
    private Notification createNotification(Member member, NotificationType type, Long refId, Map<String, Object> ctx) {
        return Notification.builder()
                .receiver(member)
                .type(type)
                .refId(refId)
                .title(getTitle(type, ctx))
                .messagePreview(getPreview(type, ctx))
                .deeplink(deeplinkOf(type, refId))
                .build();
    }

    private String deeplinkOf(NotificationType type, Long refId) {
        return switch (type) {
            case CHAT -> refId != null ? DeeplinkRoute.CHAT_ROOM.toPath(refId) : DeeplinkRoute.CHAT_LIST.toPath(null);
            case PARTNER_SUGGESTION -> DeeplinkRoute.PARTNERSHIP_SUGGESTIONS.toPath(null);
            case RECOMMENDATION -> DeeplinkRoute.STORE_DETAIL.toPath(refId);
            case ORDER -> DeeplinkRoute.NOTIFICATIONS.toPath(null);
            default -> DeeplinkRoute.HOME.toPath(null);
        };
    }

    private String getTitle(NotificationType type, Map<String, Object> ctx) {
        return switch (type) {
            case CHAT -> "새 메시지";
            case ORDER -> "주문 알림";
            case PARTNER_SUGGESTION -> "제휴 건의";
            case PARTNER_PROPOSAL -> "제휴 제안";
            case STAMP -> "스탬프 10개 달성! 이벤트 응모 완료 🎁";
            case RECOMMENDATION -> String.valueOf(ctx.get("title"));
            default -> "알림";
        };
    }

    private String getPreview(NotificationType type, Map<String, Object> ctx) {
        return switch (type) {
            case CHAT -> ctx.get("senderName") + ": " + ctx.get("message");
            case ORDER -> ctx.get("table_num") + "번 테이블에서 주문";
            case PARTNER_SUGGESTION -> "새로운 제휴 건의가 도착했습니다";
            case PARTNER_PROPOSAL -> ctx.get("partner_name") + "에서 제휴 제안";
            case STAMP -> "스탬프 10개가 적립되어 기프티콘 증정 이벤트에 자동으로 응모되었어요.";
            case RECOMMENDATION -> String.valueOf(ctx.get("body"));
            default -> "새로운 알림";
        };
    }

    @Override
    public boolean isEnabled(Long memberId, NotificationType type) {
        // ALL 스위치가 off이면 하위 타입도 전송 차단
        // CHAT은 PARTNER_ALL(파트너) 또는 ADMIN_ALL(어드민) 둘 다 커버 가능 → 둘 다 체크
        List<NotificationType> allTypes = switch (type) {
            case CHAT -> List.of(NotificationType.PARTNER_ALL, NotificationType.ADMIN_ALL);
            case ORDER -> List.of(NotificationType.PARTNER_ALL);
            case PARTNER_SUGGESTION, PARTNER_PROPOSAL -> List.of(NotificationType.ADMIN_ALL);
            default -> List.of();
        };

        for (NotificationType allType : allTypes) {
            boolean allEnabled = notificationSettingRepository
                    .findByMemberIdAndType(memberId, allType)
                    .map(ns -> Boolean.TRUE.equals(ns.getEnabled()))
                    .orElse(true);
            if (!allEnabled) return false;
        }

        return notificationSettingRepository
                .findByMemberIdAndType(memberId, type)
                .map(ns -> Boolean.TRUE.equals(ns.getEnabled()))
                .orElse(true);
    }

    private boolean toggleSingle(Member member, NotificationType type) {
        NotificationSetting setting = notificationSettingRepository
                .findByMemberIdAndType(member.getId(), type)
                .orElse(NotificationSetting.builder()
                        .member(member)
                        .type(type)
                        .enabled(true)
                        .build());

        setting.toggle();
        notificationSettingRepository.save(setting);
        return setting.getEnabled();
    }

    private void setSingle(Member member, NotificationType type, boolean enabled) {
        NotificationSetting setting = notificationSettingRepository
                .findByMemberIdAndType(member.getId(), type)
                .orElse(NotificationSetting.builder()
                        .member(member)
                        .type(type)
                        .enabled(true)
                        .build());

        setting.changeEnabled(enabled);
        notificationSettingRepository.save(setting);
    }

    private Map<String, Boolean> buildToggleResult(Long memberId, UserRole role) {
        EnumSet<NotificationType> visibleTypes = switch (role) {
            case ADMIN ->
                EnumSet.of(
                        NotificationType.ADMIN_ALL,
                        NotificationType.CHAT,
                        NotificationType.PARTNER_SUGGESTION,
                        NotificationType.PARTNER_PROPOSAL);
            case PARTNER -> EnumSet.of(NotificationType.PARTNER_ALL, NotificationType.CHAT, NotificationType.ORDER);
            case STUDENT -> EnumSet.of(NotificationType.STAMP, NotificationType.RECOMMENDATION);
            case BACKOFFICE -> EnumSet.noneOf(NotificationType.class);
        };

        Map<String, Boolean> result = new LinkedHashMap<>();
        visibleTypes.forEach(t -> result.put(t.name(), true));

        notificationSettingRepository.findAllByMemberId(memberId).forEach(s -> {
            if (visibleTypes.contains(s.getType())) {
                result.put(s.getType().name(), Boolean.TRUE.equals(s.getEnabled()));
            }
        });

        return result;
    }
}
