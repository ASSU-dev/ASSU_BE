package com.assu.server.domain.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.dto.common.TokensDTO;
import com.assu.server.domain.auth.dto.login.CommonLoginRequestDTO;
import com.assu.server.domain.auth.dto.login.LoginResponseDTO;
import com.assu.server.domain.auth.dto.login.RefreshResponseDTO;
import com.assu.server.domain.auth.dto.ssu.USaintAuthResponseDTO;
import com.assu.server.domain.auth.entity.enums.AuthRealm;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.security.adapter.RealmAuthAdapter;
import com.assu.server.domain.auth.security.jwt.JwtUtil;
import com.assu.server.domain.auth.security.userdetails.CommonUserDetails;
import com.assu.server.domain.auth.service.profile.StudentProfileWriter;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import io.jsonwebtoken.Claims;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class LoginServiceImplTest {

    private LoginServiceImpl loginService;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private StudentProfileWriter studentProfileWriter;

    @Mock
    private UserBasicInfoReader userBasicInfoReader;

    @Mock
    private RealmAuthAdapter commonAdapter;

    @Mock
    private LoginAttemptLimiter loginAttemptLimiter;

    @Mock
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        loginService = new LoginServiceImpl(
                authenticationManager,
                jwtUtil,
                studentProfileWriter,
                mock(MemberRepository.class),
                userBasicInfoReader,
                new SimpleMeterRegistry(),
                loginAttemptLimiter,
                List.of(commonAdapter),
                transactionTemplate);
        lenient()
                .when(transactionTemplate.execute(any()))
                .thenAnswer(
                        inv -> inv.<TransactionCallback<Object>>getArgument(0).doInTransaction(null));
    }

    @Test
    @DisplayName("백오피스 계정이 공통 로그인을 시도하면 비밀번호가 맞아도 일반 로그인 실패로 응답하고 시도 횟수를 초기화하지 않는다")
    void loginCommon_whenBackofficeAccount_thenFailsLikeBadCredentialsWithoutReset() {
        // given
        CommonLoginRequestDTO request = new CommonLoginRequestDTO("back@assu.com", "password1!");

        CommonUserDetails userDetails = new CommonUserDetails(
                "back@assu.com", "encoded", true, List.of(), ActivationStatus.ACTIVE, UserRole.BACKOFFICE);

        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(userDetails);
        when(authenticationManager.authenticate(any())).thenReturn(authentication);

        when(commonAdapter.supports(AuthRealm.COMMON)).thenReturn(true);

        // when & then
        assertThrows(BadCredentialsException.class, () -> loginService.loginCommon(request));
        verify(loginAttemptLimiter).checkAttempt("back@assu.com");
        verify(loginAttemptLimiter, never()).reset(any());
        verify(jwtUtil, never()).issueTokens(any(), any(), any(), any());
    }

    @Test
    @DisplayName("공통 로그인 성공 시 회원 정보와 발급된 토큰이 담긴 응답을 반환한다")
    void loginCommon_Success_ReturnsTokens() {
        // 1. Given
        CommonLoginRequestDTO request = new CommonLoginRequestDTO("partner@assu.com", "password1!");

        CommonUserDetails userDetails = new CommonUserDetails(
                "partner@assu.com", "encoded", true, List.of(), ActivationStatus.ACTIVE, UserRole.PARTNER);

        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("partner@assu.com");
        when(authentication.getPrincipal()).thenReturn(userDetails);
        when(authenticationManager.authenticate(any())).thenReturn(authentication);

        when(commonAdapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(commonAdapter.authRealmValue()).thenReturn("COMMON");

        Member member = mock(Member.class);
        when(member.getId()).thenReturn(5L);
        when(member.getRole()).thenReturn(UserRole.PARTNER);
        when(member.getIsActivated()).thenReturn(ActivationStatus.ACTIVE);
        when(commonAdapter.loadMember("partner@assu.com")).thenReturn(member);

        TokensDTO tokens = TokensDTO.of("access-token", "refresh-token");
        when(jwtUtil.issueTokens(5L, "partner@assu.com", UserRole.PARTNER, "COMMON"))
                .thenReturn(tokens);

        // 2. When
        LoginResponseDTO response = loginService.loginCommon(request);

        // 3. Then
        assertEquals(5L, response.memberId());
        assertEquals(UserRole.PARTNER, response.role());
        assertEquals(ActivationStatus.ACTIVE, response.status());
        assertEquals("access-token", response.tokens().accessToken());
        assertEquals("refresh-token", response.tokens().refreshToken());
        verify(loginAttemptLimiter).reset("partner@assu.com");
    }

    @Test
    @DisplayName("로그인 시도가 차단된 계정은 비밀번호를 확인하지 않고 LOGIN_ATTEMPTS_EXCEEDED 예외가 발생한다")
    void loginCommon_whenAttemptsExceeded_thenRejectsBeforeAuthentication() {
        // given
        CommonLoginRequestDTO request = new CommonLoginRequestDTO("partner@assu.com", "password1!");
        doThrow(new CustomAuthException(ErrorStatus.LOGIN_ATTEMPTS_EXCEEDED))
                .when(loginAttemptLimiter)
                .checkAttempt("partner@assu.com");

        // when
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> loginService.loginCommon(request));

        // then
        assertEquals(ErrorStatus.LOGIN_ATTEMPTS_EXCEEDED, exception.getCode());
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    @DisplayName("비밀번호가 틀리면 시도 횟수를 초기화하지 않는다")
    void loginCommon_whenBadCredentials_thenDoesNotResetAttempts() {
        // given
        CommonLoginRequestDTO request = new CommonLoginRequestDTO("partner@assu.com", "wrong-password1!");
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        // when
        assertThrows(BadCredentialsException.class, () -> loginService.loginCommon(request));

        // then
        verify(loginAttemptLimiter).checkAttempt("partner@assu.com");
        verify(loginAttemptLimiter, never()).reset(any());
    }

    @Test
    @DisplayName("미가입 학생이 로그인하면 회원가입 안내 예외가 발생한다")
    void loginSsuStudent_UnregisteredStudent_ThrowsSignupRequiredException() {
        USaintAuthResponseDTO authResponse = USaintAuthResponseDTO.of("20211438", "student", "재학", "4학년 1학기", "컴퓨터학부");
        when(commonAdapter.supports(AuthRealm.SSU)).thenReturn(true);
        doThrow(new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER))
                .when(commonAdapter)
                .loadMember("20211438");

        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> loginService.loginSsuStudent(authResponse));

        assertEquals(ErrorStatus.STUDENT_SIGNUP_REQUIRED, exception.getCode());
    }

    @Test
    @DisplayName("백오피스 전용 Refresh 토큰으로 일반 재발급을 시도하면 BACKOFFICE_USE_DEDICATED_LOGIN 예외가 발생한다")
    void refresh_BackofficeToken_ThrowsException() {
        // 1. Given
        String refreshToken = "backoffice-refresh-token";
        Claims claims = mock(Claims.class);
        when(jwtUtil.validateTokenOnlySignature(refreshToken)).thenReturn(claims);
        when(jwtUtil.isBackofficeAudience(claims)).thenReturn(true);

        // 2. When
        GeneralException exception = assertThrows(GeneralException.class, () -> loginService.refresh(refreshToken));

        // 3. Then
        assertEquals(ErrorStatus.BACKOFFICE_USE_DEDICATED_LOGIN, exception.getCode());
        verify(jwtUtil, never()).rotateRefreshToken(any());
    }

    @Test
    @DisplayName("Refresh 토큰 재발급 성공 시 회전된 새 토큰과 회원 ID를 반환한다")
    void refresh_Success_ReturnsRotatedTokens() {
        // 1. Given
        String refreshToken = "old-refresh-token";

        Claims refreshClaims = mock(Claims.class);
        when(jwtUtil.validateTokenOnlySignature(refreshToken)).thenReturn(refreshClaims);
        when(jwtUtil.isBackofficeAudience(refreshClaims)).thenReturn(false);

        TokensDTO rotated = TokensDTO.of("new-access-token", "new-refresh-token");
        when(jwtUtil.rotateRefreshToken(refreshToken)).thenReturn(rotated);

        Claims newAccessClaims = mock(Claims.class);
        when(newAccessClaims.get("userId")).thenReturn(5);
        when(jwtUtil.validateTokenOnlySignature("new-access-token")).thenReturn(newAccessClaims);

        // 2. When
        RefreshResponseDTO response = loginService.refresh(refreshToken);

        // 3. Then
        assertEquals(5L, response.memberId());
        assertEquals("new-access-token", response.newAccess());
        assertEquals("new-refresh-token", response.newRefresh());
    }
}
