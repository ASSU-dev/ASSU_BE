package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.backoffice.dto.BackofficeOutboxResponseDTO;
import com.assu.server.domain.backoffice.dto.BackofficePushLogResponseDTO;
import com.assu.server.domain.backoffice.dto.BackofficePushSendRequestDTO;
import com.assu.server.domain.backoffice.entity.BackofficePushLog;
import com.assu.server.domain.backoffice.entity.enums.PushDeeplinkRoute;
import com.assu.server.domain.backoffice.entity.enums.PushTargetType;
import com.assu.server.domain.backoffice.repository.BackofficePushLogRepository;
import com.assu.server.domain.common.dto.PageResponseDTO;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.notification.entity.Notification;
import com.assu.server.domain.notification.entity.NotificationOutbox;
import com.assu.server.domain.notification.entity.OutboxCreatedEvent;
import com.assu.server.domain.notification.repository.NotificationOutboxRepository;
import com.assu.server.domain.notification.service.NotificationBackofficeService;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.DuplicateRequestGuard;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class BackofficeNotificationServiceImpl implements BackofficeNotificationService {

    // 전체 발송은 응답이 늦어 운영자가 다시 누르기 쉬우므로 일반 요청보다 길게 막는다
    private static final Duration PUSH_DUPLICATE_TTL = Duration.ofSeconds(60);

    private final NotificationBackofficeService notificationBackofficeService;
    private final NotificationOutboxRepository outboxRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final MemberRepository memberRepository;
    private final BackofficePushLogRepository pushLogRepository;
    private final DuplicateRequestGuard duplicateRequestGuard;
    private final StoreRepository storeRepository;

    @Override
    public void sendPush(BackofficePushSendRequestDTO request, Long sentByMemberId) {
        String deeplink = resolveDeeplink(request);

        duplicateRequestGuard.acquire(
                "backoffice-push",
                sentByMemberId,
                PUSH_DUPLICATE_TTL,
                request.targetType(),
                request.receiverId(),
                request.title(),
                request.body(),
                deeplink);

        List<Long> recipientIds = resolveRecipientIds(request);

        for (Long id : recipientIds) {
            notificationBackofficeService.createAndQueue(id, request.title(), request.body(), deeplink);
        }

        pushLogRepository.save(BackofficePushLog.builder()
                .targetType(request.targetType())
                .receiverId(request.targetType() == PushTargetType.INDIVIDUAL ? request.receiverId() : null)
                .title(request.title())
                .body(request.body())
                .deepLink(deeplink)
                .sentByMemberId(sentByMemberId)
                .recipientCount(recipientIds.size())
                .sentAt(LocalDateTime.now())
                .build());
    }

    private String resolveDeeplink(BackofficePushSendRequestDTO request) {
        PushDeeplinkRoute route = request.deeplinkRoute() != null ? request.deeplinkRoute() : PushDeeplinkRoute.HOME;
        String deeplink = route.getRoute().toPath(request.deeplinkTargetId());

        if (route == PushDeeplinkRoute.STORE_DETAIL && !storeRepository.existsById(request.deeplinkTargetId())) {
            throw new DatabaseException(ErrorStatus.NO_SUCH_STORE);
        }
        return deeplink;
    }

    private List<Long> resolveRecipientIds(BackofficePushSendRequestDTO request) {
        return switch (request.targetType()) {
            case INDIVIDUAL -> {
                if (request.receiverId() == null) {
                    throw new GeneralException(ErrorStatus.RECEIVER_ID_REQUIRED);
                }
                memberRepository
                        .findMemberById(request.receiverId())
                        .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_MEMBER));
                yield List.of(request.receiverId());
            }
            case ALL -> memberRepository.findAllIds();
            case STUDENT -> memberRepository.findIdsByRole(UserRole.STUDENT);
            case ADMIN -> memberRepository.findIdsByRole(UserRole.ADMIN);
            case PARTNER -> memberRepository.findIdsByRole(UserRole.PARTNER);
        };
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<BackofficePushLogResponseDTO> getPushLogs(String keyword, int page, int size) {
        if (page < 1) throw new GeneralException(ErrorStatus.PAGE_UNDER_ONE);
        if (size < 1 || size > 200) throw new GeneralException(ErrorStatus.PAGE_SIZE_INVALID);

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<BackofficePushLogResponseDTO> result;
        if (keyword != null && !keyword.isBlank()) {
            result = pushLogRepository
                    .findByTitleContainingOrBodyContaining(keyword, keyword, pageable)
                    .map(BackofficePushLogResponseDTO::from);
        } else {
            result = pushLogRepository.findAll(pageable).map(BackofficePushLogResponseDTO::from);
        }
        return PageResponseDTO.of(result);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<BackofficeOutboxResponseDTO> getFailedOutboxes(int page, int size) {
        if (page < 1) throw new GeneralException(ErrorStatus.PAGE_UNDER_ONE);
        if (size < 1 || size > 200) throw new GeneralException(ErrorStatus.PAGE_SIZE_INVALID);

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<BackofficeOutboxResponseDTO> result = outboxRepository
                .findByStatus(NotificationOutbox.Status.FAILED, pageable)
                .map(BackofficeOutboxResponseDTO::from);
        return PageResponseDTO.of(result);
    }

    @Override
    public void retryOutbox(Long outboxId) {
        NotificationOutbox outbox = outboxRepository
                .findById(outboxId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.OUTBOX_NOT_FOUND));

        if (outbox.getStatus() != NotificationOutbox.Status.FAILED) {
            throw new DatabaseException(ErrorStatus.OUTBOX_NOT_FAILED);
        }

        outboxRepository.resetToPendingById(outboxId, LocalDateTime.now().plus(NotificationOutbox.PUBLISH_GRACE));

        Notification n = outbox.getNotification();
        eventPublisher.publishEvent(new OutboxCreatedEvent(
                outbox.getId(),
                n.getReceiver().getId(),
                n.getTitle(),
                n.getMessagePreview(),
                n.getType().name(),
                n.getRefId(),
                n.getDeeplink(),
                n.getId()));
    }
}
