package com.assu.server.domain.notification.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.notification.dto.NotificationMessageDTO;
import com.assu.server.infra.firebase.FcmClient;
import com.rabbitmq.client.Channel;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class NotificationListenerTest {

    private static final long TAG = 7L;
    private static final Long OUTBOX_ID = 1L;
    private static final Long RECEIVER_ID = 10L;

    private FcmClient fcmClient;
    private OutboxStatusService outboxStatus;
    private Channel channel;
    private NotificationListener listener;

    @BeforeEach
    void setUp() {
        fcmClient = mock(FcmClient.class);
        outboxStatus = mock(OutboxStatusService.class);
        channel = mock(Channel.class);
        listener = new NotificationListener(fcmClient, outboxStatus, new SimpleMeterRegistry());
        when(outboxStatus.claimForSending(OUTBOX_ID)).thenReturn(true);
    }

    @Test
    void onMessage_whenAllTokensFailWithRetryableErrors_thenSchedulesRetry() throws Exception {
        when(fcmClient.sendToMemberId(anyLong(), any(), any(), any(), any()))
                .thenReturn(new FcmClient.FcmResult(0, 2, 2, List.of()));

        listener.onMessage(message(), channel, TAG);

        verify(outboxStatus).scheduleRetry(OUTBOX_ID);
        verify(outboxStatus, never()).markSent(OUTBOX_ID);
        verify(channel).basicAck(TAG, false);
    }

    @Test
    void onMessage_whenSomeTokensSucceed_thenMarksSentWithoutRetry() throws Exception {
        when(fcmClient.sendToMemberId(anyLong(), any(), any(), any(), any()))
                .thenReturn(new FcmClient.FcmResult(1, 1, 1, List.of()));

        listener.onMessage(message(), channel, TAG);

        verify(outboxStatus).markSent(OUTBOX_ID);
        verify(outboxStatus, never()).scheduleRetry(OUTBOX_ID);
    }

    @Test
    void onMessage_whenMarkSentKeepsFailingAfterDelivery_thenAcksAndRetriesInBackground() throws Exception {
        ReflectionTestUtils.setField(listener, "deferredMarkSentDelayMillis", 10L);
        when(fcmClient.sendToMemberId(anyLong(), any(), any(), any(), any()))
                .thenReturn(new FcmClient.FcmResult(1, 0, 0, List.of()));
        doThrow(new IllegalStateException("db down"))
                .doThrow(new IllegalStateException("db down"))
                .doThrow(new IllegalStateException("db down"))
                .doThrow(new IllegalStateException("db down"))
                .doNothing()
                .when(outboxStatus)
                .markSent(OUTBOX_ID);

        listener.onMessage(message(), channel, TAG);

        verify(outboxStatus, timeout(2000).times(5)).markSent(OUTBOX_ID);
        verify(outboxStatus, never()).markFailed(OUTBOX_ID);
        verify(outboxStatus, never()).scheduleRetry(OUTBOX_ID);
        verify(channel).basicAck(TAG, false);
    }

    @Test
    void onMessage_whenMarkSentFailsOnce_thenRetriesAndSucceeds() throws Exception {
        when(fcmClient.sendToMemberId(anyLong(), any(), any(), any(), any()))
                .thenReturn(new FcmClient.FcmResult(1, 0, 0, List.of()));
        doThrow(new IllegalStateException("db blip"))
                .doNothing()
                .when(outboxStatus)
                .markSent(OUTBOX_ID);

        listener.onMessage(message(), channel, TAG);

        verify(outboxStatus, times(2)).markSent(OUTBOX_ID);
        verify(outboxStatus, never()).markFailed(OUTBOX_ID);
        verify(channel).basicAck(TAG, false);
    }

    @Test
    void onMessage_whenClaimFails_thenAcksWithoutSending() throws Exception {
        when(outboxStatus.claimForSending(OUTBOX_ID)).thenThrow(new IllegalStateException("db down"));

        listener.onMessage(message(), channel, TAG);

        verify(fcmClient, never()).sendToMemberId(anyLong(), any(), any(), any(), any());
        verify(channel).basicAck(TAG, false);
    }

    @Test
    void onMessage_whenAlreadyClaimedByOtherConsumer_thenAcksWithoutSending() throws Exception {
        when(outboxStatus.claimForSending(OUTBOX_ID)).thenReturn(false);

        listener.onMessage(message(), channel, TAG);

        verify(fcmClient, never()).sendToMemberId(anyLong(), any(), any(), any(), any());
        verify(channel).basicAck(TAG, false);
    }

    @Test
    void onMessage_whenOrderNotification_thenSendsWithUrgentTier() throws Exception {
        when(fcmClient.sendToMemberId(anyLong(), any(), any(), any(), any()))
                .thenReturn(new FcmClient.FcmResult(1, 0, 0, List.of()));
        NotificationMessageDTO order = new NotificationMessageDTO(
                String.valueOf(OUTBOX_ID), RECEIVER_ID, "title", "body", Map.of("type", "ORDER"));

        listener.onMessage(order, channel, TAG);

        verify(fcmClient).sendToMemberId(eq(RECEIVER_ID), eq(FcmClient.PushTier.URGENT), any(), any(), any());
    }

    private NotificationMessageDTO message() {
        return new NotificationMessageDTO(String.valueOf(OUTBOX_ID), RECEIVER_ID, "title", "body", Map.of());
    }
}
