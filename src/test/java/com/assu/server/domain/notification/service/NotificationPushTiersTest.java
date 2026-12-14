package com.assu.server.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.assu.server.infra.firebase.FcmClient.PushTier;
import org.junit.jupiter.api.Test;

class NotificationPushTiersTest {

    @Test
    void of_whenChatOrOrder_thenUrgent() {
        assertThat(NotificationPushTiers.of("CHAT")).isEqualTo(PushTier.URGENT);
        assertThat(NotificationPushTiers.of("ORDER")).isEqualTo(PushTier.URGENT);
    }

    @Test
    void of_whenBackoffice_thenMarketing() {
        assertThat(NotificationPushTiers.of("BACKOFFICE")).isEqualTo(PushTier.MARKETING);
    }

    @Test
    void of_whenOtherOrUnknownType_thenNormal() {
        assertThat(NotificationPushTiers.of("STAMP")).isEqualTo(PushTier.NORMAL);
        assertThat(NotificationPushTiers.of("PARTNER_PROPOSAL")).isEqualTo(PushTier.NORMAL);
        assertThat(NotificationPushTiers.of("")).isEqualTo(PushTier.NORMAL);
        assertThat(NotificationPushTiers.of(null)).isEqualTo(PushTier.NORMAL);
    }
}
