package com.assu.server.domain.deviceToken.service;

import static org.mockito.Mockito.verify;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.auth.event.MemberWithdrawnEvent;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.deviceToken.repository.DeviceTokenRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DeviceTokenMemberEventListenerTest {

    @Mock
    private DeviceTokenRepository deviceTokenRepository;

    @InjectMocks
    private DeviceTokenMemberEventListener listener;

    @Test
    @DisplayName("탈퇴하면 등록된 FCM 디바이스 토큰을 모두 삭제한다")
    void deleteTokensOnWithdrawal_whenWithdrawn_thenDeletesAllTokens() {
        // when
        listener.deleteTokensOnWithdrawal(new MemberWithdrawnEvent(7L, UserRole.STUDENT));

        // then
        verify(deviceTokenRepository).deleteAllByMemberId(7L);
    }

    @Test
    @DisplayName("하드 삭제하면 등록된 FCM 디바이스 토큰을 모두 삭제한다")
    void deleteTokensOnHardDeletion_whenHardDeleted_thenDeletesAllTokens() {
        // when
        listener.deleteTokensOnHardDeletion(new MemberHardDeletionEvent(7L, UserRole.PARTNER));

        // then
        verify(deviceTokenRepository).deleteAllByMemberId(7L);
    }
}
