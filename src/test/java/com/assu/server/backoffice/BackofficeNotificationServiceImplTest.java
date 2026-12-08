package com.assu.server.backoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.backoffice.dto.BackofficePushSendRequestDTO;
import com.assu.server.domain.backoffice.entity.BackofficePushLog;
import com.assu.server.domain.backoffice.entity.enums.PushDeeplinkRoute;
import com.assu.server.domain.backoffice.entity.enums.PushTargetType;
import com.assu.server.domain.backoffice.repository.BackofficePushLogRepository;
import com.assu.server.domain.backoffice.service.BackofficeNotificationServiceImpl;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.notification.repository.NotificationOutboxRepository;
import com.assu.server.domain.notification.service.NotificationBackofficeService;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.global.util.DuplicateRequestGuard;
import com.assu.server.support.InMemoryDuplicateRequestGuard;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class BackofficeNotificationServiceImplTest {

    private static final Long OPERATOR_ID = 1L;

    @InjectMocks
    private BackofficeNotificationServiceImpl backofficeNotificationService;

    @Mock
    private NotificationBackofficeService notificationBackofficeService;

    @Mock
    private NotificationOutboxRepository outboxRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private BackofficePushLogRepository pushLogRepository;

    @Mock
    private StoreRepository storeRepository;

    @Spy
    private DuplicateRequestGuard duplicateRequestGuard = InMemoryDuplicateRequestGuard.create();

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void sendPush_whenSamePushSentTwice_thenQueuesAndLogsOnlyOnce() {
        // given
        BackofficePushSendRequestDTO request = new BackofficePushSendRequestDTO(
                PushTargetType.ALL, null, "공지사항", "안녕하세요", PushDeeplinkRoute.NOTIFICATIONS, null);
        when(memberRepository.findAllIds()).thenReturn(List.of(10L, 11L));
        backofficeNotificationService.sendPush(request, OPERATOR_ID);

        // when & then
        assertThatThrownBy(() -> backofficeNotificationService.sendPush(request, OPERATOR_ID))
                .isInstanceOf(GeneralException.class)
                .extracting("code")
                .isEqualTo(ErrorStatus.DUPLICATE_REQUEST);
        verify(notificationBackofficeService, times(2))
                .createAndQueue(anyLong(), anyString(), anyString(), anyString());
        verify(pushLogRepository, times(1)).save(any(BackofficePushLog.class));
    }

    @Test
    void sendPush_whenDifferentContent_thenSendsBoth() {
        // given
        when(memberRepository.findAllIds()).thenReturn(List.of(10L));

        // when
        backofficeNotificationService.sendPush(
                new BackofficePushSendRequestDTO(PushTargetType.ALL, null, "공지사항", "첫 번째", null, null), OPERATOR_ID);
        backofficeNotificationService.sendPush(
                new BackofficePushSendRequestDTO(PushTargetType.ALL, null, "공지사항", "두 번째", null, null), OPERATOR_ID);

        // then
        verify(pushLogRepository, times(2)).save(any(BackofficePushLog.class));
    }

    @Test
    void sendPush_whenFirstAttemptRolledBack_thenRetryIsAllowed() {
        // given
        BackofficePushSendRequestDTO request =
                new BackofficePushSendRequestDTO(PushTargetType.INDIVIDUAL, 42L, "공지사항", "안녕하세요", null, null);
        when(memberRepository.findMemberById(42L))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(mock(Member.class)));
        TransactionSynchronizationManager.initSynchronization();
        assertThatThrownBy(() -> backofficeNotificationService.sendPush(request, OPERATOR_ID))
                .isInstanceOf(DatabaseException.class);
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        TransactionSynchronizationManager.clearSynchronization();

        // when & then
        assertThatCode(() -> backofficeNotificationService.sendPush(request, OPERATOR_ID))
                .doesNotThrowAnyException();
        verify(pushLogRepository, times(1)).save(any(BackofficePushLog.class));
    }

    @Test
    void sendPush_whenRouteMissing_thenSendsHomeDeeplink() {
        // given
        when(memberRepository.findAllIds()).thenReturn(List.of(10L));

        // when
        backofficeNotificationService.sendPush(
                new BackofficePushSendRequestDTO(PushTargetType.ALL, null, "공지사항", "본문", null, null), OPERATOR_ID);

        // then
        verify(notificationBackofficeService).createAndQueue(10L, "공지사항", "본문", "/home");
    }

    @Test
    void sendPush_whenStoreDetailWithExistingStore_thenSendsStorePath() {
        // given
        when(storeRepository.existsById(34L)).thenReturn(true);
        when(memberRepository.findIdsByRole(UserRole.STUDENT)).thenReturn(List.of(10L));

        // when
        backofficeNotificationService.sendPush(
                new BackofficePushSendRequestDTO(
                        PushTargetType.STUDENT, null, "제휴 홍보", "본문", PushDeeplinkRoute.STORE_DETAIL, 34L),
                OPERATOR_ID);

        // then
        verify(notificationBackofficeService).createAndQueue(10L, "제휴 홍보", "본문", "/stores/34");
        ArgumentCaptor<BackofficePushLog> logCaptor = ArgumentCaptor.forClass(BackofficePushLog.class);
        verify(pushLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getDeepLink()).isEqualTo("/stores/34");
    }

    @Test
    void sendPush_whenStoreDetailWithoutTargetId_thenThrows() {
        // given
        BackofficePushSendRequestDTO request = new BackofficePushSendRequestDTO(
                PushTargetType.STUDENT, null, "제휴 홍보", "본문", PushDeeplinkRoute.STORE_DETAIL, null);

        // when & then
        assertThatThrownBy(() -> backofficeNotificationService.sendPush(request, OPERATOR_ID))
                .isInstanceOf(GeneralException.class)
                .extracting("code")
                .isEqualTo(ErrorStatus.DEEPLINK_TARGET_ID_REQUIRED);
        verify(notificationBackofficeService, never()).createAndQueue(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void sendPush_whenStoreNotFound_thenThrows() {
        // given
        when(storeRepository.existsById(999L)).thenReturn(false);
        BackofficePushSendRequestDTO request = new BackofficePushSendRequestDTO(
                PushTargetType.STUDENT, null, "제휴 홍보", "본문", PushDeeplinkRoute.STORE_DETAIL, 999L);

        // when & then
        assertThatThrownBy(() -> backofficeNotificationService.sendPush(request, OPERATOR_ID))
                .isInstanceOf(DatabaseException.class)
                .extracting("code")
                .isEqualTo(ErrorStatus.NO_SUCH_STORE);
        verify(notificationBackofficeService, never()).createAndQueue(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void sendPush_whenTargetIdGivenForRouteWithoutId_thenThrows() {
        // given
        BackofficePushSendRequestDTO request =
                new BackofficePushSendRequestDTO(PushTargetType.ALL, null, "공지사항", "본문", PushDeeplinkRoute.HOME, 1L);

        // when & then
        assertThatThrownBy(() -> backofficeNotificationService.sendPush(request, OPERATOR_ID))
                .isInstanceOf(GeneralException.class)
                .extracting("code")
                .isEqualTo(ErrorStatus.DEEPLINK_TARGET_ID_NOT_ALLOWED);
        verify(storeRepository, never()).existsById(eq(1L));
    }
}
