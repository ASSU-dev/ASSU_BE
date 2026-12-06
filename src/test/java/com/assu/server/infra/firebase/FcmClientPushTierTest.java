package com.assu.server.infra.firebase;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FcmClientPushTierTest {

    @Test
    void of_whenChatOrOrder_thenUrgent() {
        assertThat(FcmClient.PushTier.of("CHAT")).isEqualTo(FcmClient.PushTier.URGENT);
        assertThat(FcmClient.PushTier.of("ORDER")).isEqualTo(FcmClient.PushTier.URGENT);
    }

    @Test
    void of_whenBackoffice_thenMarketing() {
        assertThat(FcmClient.PushTier.of("BACKOFFICE")).isEqualTo(FcmClient.PushTier.MARKETING);
    }

    @Test
    void of_whenOtherOrUnknownType_thenNormal() {
        assertThat(FcmClient.PushTier.of("STAMP")).isEqualTo(FcmClient.PushTier.NORMAL);
        assertThat(FcmClient.PushTier.of("PARTNER_PROPOSAL")).isEqualTo(FcmClient.PushTier.NORMAL);
        assertThat(FcmClient.PushTier.of("")).isEqualTo(FcmClient.PushTier.NORMAL);
        assertThat(FcmClient.PushTier.of(null)).isEqualTo(FcmClient.PushTier.NORMAL);
    }
}
