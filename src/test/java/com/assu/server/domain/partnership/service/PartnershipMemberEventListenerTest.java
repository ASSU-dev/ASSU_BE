package com.assu.server.domain.partnership.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.assu.server.domain.auth.event.MemberRestoredEvent;
import com.assu.server.domain.auth.event.MemberWithdrawnEvent;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.partnership.repository.PaperRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PartnershipMemberEventListenerTest {

    private static final Long MEMBER_ID = 7L;
    private static final List<ActivationStatus> DEACTIVATION_TARGETS =
            List.of(ActivationStatus.ACTIVE, ActivationStatus.SUSPEND, ActivationStatus.BLANK);

    @Mock
    private PaperRepository paperRepository;

    @InjectMocks
    private PartnershipMemberEventListener listener;

    @Test
    @DisplayName("제휴업체가 탈퇴하면 ACTIVE/SUSPEND/BLANK 제휴를 INACTIVE로 전환한다")
    void deactivatePapers_whenPartnerWithdrawn_thenDeactivatesPartnerPapers() {
        // when
        listener.deactivatePapers(new MemberWithdrawnEvent(MEMBER_ID, UserRole.PARTNER));

        // then
        verify(paperRepository, times(1))
                .deactivateByPartnerWithdrawal(MEMBER_ID, DEACTIVATION_TARGETS, ActivationStatus.INACTIVE);
        verify(paperRepository, never()).deactivateByAdminWithdrawal(anyLong(), any(), any());
    }

    @Test
    @DisplayName("학생회가 탈퇴하면 학생회 명의의 ACTIVE/SUSPEND/BLANK 제휴를 INACTIVE로 전환한다")
    void deactivatePapers_whenAdminWithdrawn_thenDeactivatesAdminPapers() {
        // when
        listener.deactivatePapers(new MemberWithdrawnEvent(MEMBER_ID, UserRole.ADMIN));

        // then
        verify(paperRepository, times(1))
                .deactivateByAdminWithdrawal(MEMBER_ID, DEACTIVATION_TARGETS, ActivationStatus.INACTIVE);
        verify(paperRepository, never()).deactivateByPartnerWithdrawal(anyLong(), any(), any());
    }

    @Test
    @DisplayName("학생이 탈퇴하면 제휴 상태를 변경하지 않는다")
    void deactivatePapers_whenStudentWithdrawn_thenDoesNotTouchPapers() {
        // when
        listener.deactivatePapers(new MemberWithdrawnEvent(MEMBER_ID, UserRole.STUDENT));

        // then
        verify(paperRepository, never()).deactivateByPartnerWithdrawal(anyLong(), any(), any());
        verify(paperRepository, never()).deactivateByAdminWithdrawal(anyLong(), any(), any());
    }

    @Test
    @DisplayName("학생회를 복구하면 탈퇴 시 비활성화된 학생회 제휴를 원래 상태로 되돌린다")
    void restorePapers_whenAdminRestored_thenRestoresAdminPapers() {
        // when
        listener.restorePapers(new MemberRestoredEvent(MEMBER_ID, UserRole.ADMIN));

        // then
        verify(paperRepository, times(1))
                .restoreByAdminRestoration(
                        eq(MEMBER_ID),
                        any(LocalDate.class),
                        eq(ActivationStatus.ACTIVE),
                        eq(ActivationStatus.INACTIVE));
        verify(paperRepository, never()).restoreByPartnerRestoration(anyLong(), any(), any(), any());
    }

    @Test
    @DisplayName("제휴업체를 복구하면 탈퇴 시 비활성화된 제휴를 원래 상태로 되돌린다")
    void restorePapers_whenPartnerRestored_thenRestoresPartnerPapers() {
        // when
        listener.restorePapers(new MemberRestoredEvent(MEMBER_ID, UserRole.PARTNER));

        // then
        verify(paperRepository, times(1))
                .restoreByPartnerRestoration(
                        eq(MEMBER_ID),
                        any(LocalDate.class),
                        eq(ActivationStatus.ACTIVE),
                        eq(ActivationStatus.INACTIVE));
    }

    @Test
    @DisplayName("학생을 복구하면 제휴 상태를 변경하지 않는다")
    void restorePapers_whenStudentRestored_thenDoesNotTouchPapers() {
        // when
        listener.restorePapers(new MemberRestoredEvent(MEMBER_ID, UserRole.STUDENT));

        // then
        verify(paperRepository, never()).restoreByPartnerRestoration(anyLong(), any(), any(), any());
        verify(paperRepository, never()).restoreByAdminRestoration(anyLong(), any(), any(), any());
    }
}
