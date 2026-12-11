package com.assu.server.domain.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.event.MemberRestoredEvent;
import com.assu.server.domain.auth.event.MemberWithdrawnEvent;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.security.jwt.JwtUtil;
import com.assu.server.domain.auth.service.profile.MemberPhoneReader;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import io.jsonwebtoken.Claims;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class WithdrawalServiceImplTest {

    private WithdrawalServiceImpl withdrawalService;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private PhoneAuthService phoneAuthService;

    @Mock
    private MemberPhoneReader partnerPhoneReader;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private static final String AUTHORIZATION = "Bearer access-token";
    private static final String RAW_TOKEN = "access-token";
    private static final Long MEMBER_ID = 7L;

    @BeforeEach
    void setUp() {
        lenient().when(partnerPhoneReader.role()).thenReturn(UserRole.PARTNER);
        withdrawalService = new WithdrawalServiceImpl(
                memberRepository, jwtUtil, phoneAuthService, List.of(partnerPhoneReader), eventPublisher);
    }

    private void stubTokenExtraction() {
        Claims claims = mock(Claims.class);
        when(claims.get("userId")).thenReturn(MEMBER_ID.intValue());
        when(jwtUtil.getTokenFromHeader(AUTHORIZATION)).thenReturn(RAW_TOKEN);
        when(jwtUtil.validateTokenOnlySignature(RAW_TOKEN)).thenReturn(claims);
    }

    @Test
    @DisplayName("존재하지 않는 회원이 탈퇴를 요청하면 NO_SUCH_MEMBER 예외가 발생한다")
    void withdrawCurrentUser_MemberNotFound_ThrowsException() {
        // 1. Given
        stubTokenExtraction();
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.empty());

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> withdrawalService.withdrawCurrentUser(AUTHORIZATION));

        // 3. Then
        assertEquals(ErrorStatus.NO_SUCH_MEMBER, exception.getCode());
        verify(jwtUtil, never()).blacklistAccess(anyString());
    }

    @Test
    @DisplayName("이미 탈퇴한 회원이 다시 탈퇴를 요청하면 MEMBER_ALREADY_WITHDRAWN 예외가 발생한다")
    void withdrawCurrentUser_AlreadyWithdrawn_ThrowsException() {
        // 1. Given
        stubTokenExtraction();
        Member member = mock(Member.class);
        when(member.isWithdrawn()).thenReturn(true);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member));

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> withdrawalService.withdrawCurrentUser(AUTHORIZATION));

        // 3. Then
        assertEquals(ErrorStatus.MEMBER_ALREADY_WITHDRAWN, exception.getCode());
        verify(member, never()).withdraw();
        verify(memberRepository, never()).save(any());
        verify(jwtUtil, never()).removeAllRefreshTokens(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("탈퇴 성공 시 소프트 삭제 처리하고 Refresh 토큰 제거 및 Access 토큰을 블랙리스트에 등록한다")
    void withdrawCurrentUser_Success_SoftDeletesAndRevokesTokens() {
        // 1. Given
        stubTokenExtraction();
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        when(member.isWithdrawn()).thenReturn(false);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member));

        // 2. When
        withdrawalService.withdrawCurrentUser(AUTHORIZATION);

        // 3. Then
        verify(member, times(1)).withdraw();
        verify(memberRepository, times(1)).save(member);
        verify(eventPublisher, times(1)).publishEvent(new MemberWithdrawnEvent(MEMBER_ID, null));
        verify(jwtUtil, times(1)).removeAllRefreshTokens(MEMBER_ID);
        verify(jwtUtil, times(1)).revokeAllAccessTokensSince(MEMBER_ID);
        verify(jwtUtil, times(1)).blacklistAccess(RAW_TOKEN);
    }

    @Test
    @DisplayName("백오피스 강제 탈퇴(withdrawMember(Member)) 시에도 회원 단위 Access 토큰 무효화가 적용된다")
    void withdrawMember_ByMemberEntity_RevokesAllAccessTokens() {
        // 1. Given
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        when(member.isWithdrawn()).thenReturn(false);

        // 2. When
        withdrawalService.withdrawMember(member);

        // 3. Then
        verify(jwtUtil, times(1)).removeAllRefreshTokens(MEMBER_ID);
        verify(jwtUtil, times(1)).revokeAllAccessTokensSince(MEMBER_ID);
        verify(jwtUtil, never()).blacklistAccess(anyString());
    }

    @Test
    @DisplayName("제휴업체가 탈퇴하면 역할을 담은 탈퇴 이벤트를 발행해 각 도메인이 자기 데이터를 정리하게 한다")
    void withdrawMember_Partner_PublishesWithdrawnEvent() {
        // 1. Given
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        when(member.isWithdrawn()).thenReturn(false);
        when(member.getRole()).thenReturn(UserRole.PARTNER);

        // 2. When
        withdrawalService.withdrawMember(member);

        // 3. Then
        verify(eventPublisher, times(1)).publishEvent(new MemberWithdrawnEvent(MEMBER_ID, UserRole.PARTNER));
    }

    @Test
    @DisplayName("제휴업체를 복구하면 복구 이벤트를 발행해 탈퇴 시 비활성화된 제휴를 되돌리게 한다")
    void restoreMember_Partner_PublishesRestoredEvent() {
        // 1. Given
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        when(member.getRole()).thenReturn(UserRole.PARTNER);
        when(partnerPhoneReader.findPhoneNum(MEMBER_ID)).thenReturn(Optional.of("01012345678"));

        // 2. When
        withdrawalService.restoreMember(member);

        // 3. Then
        verify(phoneAuthService, times(1)).assertPhoneNotInUse("01012345678");
        verify(member, times(1)).restore();
        verify(memberRepository, times(1)).save(member);
        verify(eventPublisher, times(1)).publishEvent(new MemberRestoredEvent(MEMBER_ID, UserRole.PARTNER));
    }

    @Test
    @DisplayName("탈퇴 기간 중 다른 회원이 같은 번호로 가입했다면 복구하지 않는다")
    void restoreMember_PhoneTakenByActiveMember_ThrowsExistedPhone() {
        // 1. Given
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        when(member.getRole()).thenReturn(UserRole.PARTNER);
        when(partnerPhoneReader.findPhoneNum(MEMBER_ID)).thenReturn(Optional.of("01012345678"));
        doThrow(new CustomAuthException(ErrorStatus.EXISTED_PHONE))
                .when(phoneAuthService)
                .assertPhoneNotInUse("01012345678");

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> withdrawalService.restoreMember(member));

        // 3. Then
        assertEquals(ErrorStatus.EXISTED_PHONE, exception.getCode());
        verify(member, never()).restore();
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }
}
