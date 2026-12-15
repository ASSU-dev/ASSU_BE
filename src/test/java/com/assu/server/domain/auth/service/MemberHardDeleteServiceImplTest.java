package com.assu.server.domain.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.auth.repository.CommonAuthRepository;
import com.assu.server.domain.auth.repository.SSUAuthRepository;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.infra.s3.S3FileCleaner;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class MemberHardDeleteServiceImplTest {

    private static final Long MEMBER_ID = 1L;
    private static final LocalDateTime CUTOFF = LocalDateTime.of(2026, 10, 1, 2, 0);

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private SSUAuthRepository ssuAuthRepository;

    @Mock
    private CommonAuthRepository commonAuthRepository;

    @Mock
    private S3FileCleaner s3FileCleaner;

    @InjectMocks
    private MemberHardDeleteServiceImpl memberHardDeleteService;

    @Test
    void hardDeleteMember_whenRestoredAfterTargetSelection_thenSkips() {
        // given
        Member member = givenLockedMember(null);

        // when
        boolean deleted = memberHardDeleteService.hardDeleteMember(MEMBER_ID, CUTOFF);

        // then
        assertThat(deleted).isFalse();
        verify(memberRepository, never()).delete(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void hardDeleteMember_whenWithdrawnAgainAfterCutoff_thenSkips() {
        // given
        Member member = givenLockedMember(CUTOFF.plusDays(1));

        // when
        boolean deleted = memberHardDeleteService.hardDeleteMember(MEMBER_ID, CUTOFF);

        // then
        assertThat(deleted).isFalse();
        verify(memberRepository, never()).delete(member);
    }

    @Test
    void hardDeleteImmediately_whenBackofficeMember_thenRejects() {
        // given
        Member member = mock(Member.class);
        when(member.getRole()).thenReturn(UserRole.BACKOFFICE);
        when(memberRepository.findWithLockById(MEMBER_ID)).thenReturn(Optional.of(member));

        // when & then
        assertThatThrownBy(() -> memberHardDeleteService.hardDeleteImmediately(MEMBER_ID))
                .isInstanceOf(GeneralException.class);
        verify(memberRepository, never()).delete(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void hardDeleteImmediately_whenNotWithdrawn_thenRejects() {
        // given
        Member member = mock(Member.class);
        when(member.getRole()).thenReturn(UserRole.ADMIN);
        when(member.isWithdrawn()).thenReturn(false);
        when(memberRepository.findWithLockById(MEMBER_ID)).thenReturn(Optional.of(member));

        // when & then
        assertThatThrownBy(() -> memberHardDeleteService.hardDeleteImmediately(MEMBER_ID))
                .isInstanceOf(GeneralException.class);
        verify(memberRepository, never()).delete(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void hardDeleteImmediately_whenWithdrawn_thenPublishesEventBeforeDeletingMember() {
        // given
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        when(member.getRole()).thenReturn(UserRole.PARTNER);
        when(member.isWithdrawn()).thenReturn(true);
        when(member.getProfileUrl()).thenReturn("members/1/profile.png");
        when(memberRepository.findWithLockById(MEMBER_ID)).thenReturn(Optional.of(member));

        // when
        memberHardDeleteService.hardDeleteImmediately(MEMBER_ID);

        // then
        InOrder inOrder = inOrder(eventPublisher, memberRepository);
        inOrder.verify(eventPublisher).publishEvent(new MemberHardDeletionEvent(MEMBER_ID, UserRole.PARTNER));
        inOrder.verify(memberRepository).delete(member);
        verify(s3FileCleaner).deleteAfterCommit(List.of("members/1/profile.png"));
    }

    private Member givenLockedMember(LocalDateTime deletedAt) {
        Member member = mock(Member.class);
        lenient().when(member.getId()).thenReturn(MEMBER_ID);
        when(member.isWithdrawn()).thenReturn(deletedAt != null);
        lenient().when(member.getDeletedAt()).thenReturn(deletedAt);
        when(memberRepository.findWithLockById(MEMBER_ID)).thenReturn(Optional.of(member));
        return member;
    }
}
