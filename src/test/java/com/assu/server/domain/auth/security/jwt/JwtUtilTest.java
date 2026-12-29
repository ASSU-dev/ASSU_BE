package com.assu.server.domain.auth.security.jwt;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.dto.common.TokensDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.util.PrincipalDetails;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class JwtUtilTest {

    @InjectMocks
    private JwtUtil jwtUtil;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Spy
    private MeterRegistry meterRegistry = new SimpleMeterRegistry();

    private static final String SECRET_KEY = "test-secret-key-for-jwt-util-unit-test-1234567890";
    private static final Long MEMBER_ID = 7L;
    private static final String REVOKED_BEFORE_KEY = "revoked-before:" + MEMBER_ID;

    @BeforeEach
    void setUp() {
        jwtUtil.secretKey = SECRET_KEY;
        ReflectionTestUtils.setField(jwtUtil, "accessValidSeconds", 3600);
        ReflectionTestUtils.setField(jwtUtil, "backofficeAccessValidSeconds", 1800);
    }

    private String buildAccessToken(String jti) {
        return Jwts.builder()
                .claims(Map.of("userId", 1, "role", "STUDENT"))
                .id(jti)
                .issuedAt(new Date())
                .expiration(Date.from(ZonedDateTime.now().plusSeconds(3600).toInstant()))
                .signWith(Keys.hmacShaKeyFor(SECRET_KEY.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private Claims claimsIssuedAt(long issuedAtMillis) {
        Claims claims = mock(Claims.class);
        when(claims.get("userId")).thenReturn(MEMBER_ID.intValue());
        when(claims.get("iatMillis")).thenReturn(issuedAtMillis);
        return claims;
    }

    private Claims claimsWithMemberId() {
        Claims claims = mock(Claims.class);
        when(claims.get("userId")).thenReturn(MEMBER_ID.intValue());
        return claims;
    }

    private Member withdrawnMember() {
        Member member = mock(Member.class);
        when(member.isWithdrawn()).thenReturn(true);
        return member;
    }

    private String legacyTokenWithStringAudience(String audience) throws Exception {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        long exp = ZonedDateTime.now().plusSeconds(3600).toEpochSecond();
        String header = encoder.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = encoder.encodeToString(
                ("{\"userId\":1,\"aud\":\"" + audience + "\",\"exp\":" + exp + "}").getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET_KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature =
                encoder.encodeToString(mac.doFinal((header + "." + payload).getBytes(StandardCharsets.UTF_8)));
        return header + "." + payload + "." + signature;
    }

    @Test
    @DisplayName("jjwt 업그레이드 전에 발급된 문자열 aud 토큰도 audience를 그대로 읽는다")
    void resolveAudience_whenLegacyStringAudience_thenReadsAsIs() throws Exception {
        // given
        String token = legacyTokenWithStringAudience(JwtUtil.AUD_BACKOFFICE);

        // when
        Claims claims = jwtUtil.validateTokenOnlySignature(token);

        // then
        assertEquals(JwtUtil.AUD_BACKOFFICE, jwtUtil.resolveAudience(claims));
        assertDoesNotThrow(() -> jwtUtil.assertAudience(claims, JwtUtil.AUD_BACKOFFICE));
    }

    @Test
    @DisplayName("집합으로 파싱되는 aud 토큰도 첫 값을 audience로 읽는다")
    void resolveAudience_whenAudienceParsedAsSet_thenReadsFirstValue() {
        // given
        String token = Jwts.builder()
                .claims(Map.of("userId", 1))
                .audience()
                .add(JwtUtil.AUD_APP)
                .and()
                .expiration(Date.from(ZonedDateTime.now().plusSeconds(3600).toInstant()))
                .signWith(Keys.hmacShaKeyFor(SECRET_KEY.getBytes(StandardCharsets.UTF_8)))
                .compact();

        // when
        Claims claims = jwtUtil.validateTokenOnlySignature(token);

        // then
        assertEquals(JwtUtil.AUD_APP, jwtUtil.resolveAudience(claims));
        assertDoesNotThrow(() -> jwtUtil.assertAudience(claims, JwtUtil.AUD_APP));
    }

    @Test
    @DisplayName("발급한 Access·Refresh 토큰에는 각자의 토큰 종류가 담기고 그 종류로만 검증을 통과한다")
    void issueTokens_thenEachTokenCarriesItsOwnTokenType() {
        // given
        ReflectionTestUtils.setField(jwtUtil, "refreshValidSeconds", 1209600);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // when
        TokensDTO tokens = jwtUtil.issueTokens(MEMBER_ID, "20231234", UserRole.STUDENT, "SSU");

        // then
        Claims accessClaims = jwtUtil.validateToken(tokens.accessToken());
        Claims refreshClaims = jwtUtil.validateToken(tokens.refreshToken());
        assertDoesNotThrow(() -> jwtUtil.assertTokenType(accessClaims, JwtUtil.ACCESS_TOKEN_TYPE));
        assertDoesNotThrow(() -> jwtUtil.assertTokenType(refreshClaims, JwtUtil.REFRESH_TOKEN_TYPE));
    }

    @Test
    @DisplayName("Refresh 토큰을 Access 토큰 자리에 쓰면 토큰 종류 불일치로 거부한다")
    void assertTokenType_whenRefreshTokenUsedAsAccess_thenThrowsMismatch() {
        // given
        ReflectionTestUtils.setField(jwtUtil, "refreshValidSeconds", 1209600);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        TokensDTO tokens = jwtUtil.issueTokens(MEMBER_ID, "20231234", UserRole.STUDENT, "SSU");
        Claims refreshClaims = jwtUtil.validateToken(tokens.refreshToken());

        // when
        CustomAuthException exception = assertThrows(
                CustomAuthException.class,
                () -> jwtUtil.assertTokenType(refreshClaims, JwtUtil.ACCESS_TOKEN_TYPE));

        // then
        assertEquals(ErrorStatus.JWT_TOKEN_TYPE_MISMATCH, exception.getCode());
    }

    @Test
    @DisplayName("Access 토큰을 Refresh 토큰 자리에 쓰면 토큰 종류 불일치로 거부한다")
    void assertTokenType_whenAccessTokenUsedAsRefresh_thenThrowsMismatch() {
        // given
        ReflectionTestUtils.setField(jwtUtil, "refreshValidSeconds", 1209600);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        TokensDTO tokens = jwtUtil.issueTokens(MEMBER_ID, "20231234", UserRole.STUDENT, "SSU");
        Claims accessClaims = jwtUtil.validateToken(tokens.accessToken());

        // when
        CustomAuthException exception = assertThrows(
                CustomAuthException.class,
                () -> jwtUtil.assertTokenType(accessClaims, JwtUtil.REFRESH_TOKEN_TYPE));

        // then
        assertEquals(ErrorStatus.JWT_TOKEN_TYPE_MISMATCH, exception.getCode());
    }

    @Test
    @DisplayName("토큰 종류 클레임이 없는 기존 토큰은 Access·Refresh 어느 쪽으로도 통과하지 못한다")
    void assertTokenType_whenLegacyTokenWithoutTokenType_thenThrowsMismatch() {
        // given
        Claims legacyClaims = jwtUtil.validateToken(buildAccessToken(UUID.randomUUID().toString()));

        // when
        CustomAuthException asAccess = assertThrows(
                CustomAuthException.class,
                () -> jwtUtil.assertTokenType(legacyClaims, JwtUtil.ACCESS_TOKEN_TYPE));
        CustomAuthException asRefresh = assertThrows(
                CustomAuthException.class,
                () -> jwtUtil.assertTokenType(legacyClaims, JwtUtil.REFRESH_TOKEN_TYPE));

        // then
        assertEquals(ErrorStatus.JWT_TOKEN_TYPE_MISMATCH, asAccess.getCode());
        assertEquals(ErrorStatus.JWT_TOKEN_TYPE_MISMATCH, asRefresh.getCode());
    }

    @Test
    @DisplayName("탈퇴 회원의 Access 토큰으로는 인증 객체를 만들지 않는다")
    void getAuthentication_WithdrawnMember_ThrowsRevoked() {
        // 1. Given
        String accessToken = buildAccessToken(UUID.randomUUID().toString());
        Member member = withdrawnMember();
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> jwtUtil.getAuthentication(accessToken));

        // 3. Then
        assertEquals(ErrorStatus.JWT_ACCESS_TOKEN_REVOKED, exception.getCode());
    }

    @Test
    @DisplayName("인증 객체의 role과 권한은 토큰 클레임이 아니라 DB의 현재 role을 따른다")
    void getAuthentication_whenTokenRoleDiffersFromDb_thenUsesDbRole() {
        // given
        String accessToken = buildAccessToken(UUID.randomUUID().toString());
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member(UserRole.ADMIN, ActivationStatus.ACTIVE)));

        // when
        Authentication authentication = jwtUtil.getAuthentication(accessToken);

        // then
        PrincipalDetails principal = (PrincipalDetails) authentication.getPrincipal();
        assertEquals(UserRole.ADMIN, principal.getRole());
        assertEquals(List.of("ROLE_ADMIN"), authorityNames(authentication));
        assertEquals(1L, principal.getId());
        assertEquals("1", principal.getUsername());
        assertTrue(principal.isEnabled());
    }

    @Test
    @DisplayName("비활성 회원의 인증 객체는 enabled가 false다")
    void getAuthentication_whenMemberInactive_thenPrincipalDisabled() {
        // given
        String accessToken = buildAccessToken(UUID.randomUUID().toString());
        when(memberRepository.findById(1L))
                .thenReturn(Optional.of(member(UserRole.STUDENT, ActivationStatus.INACTIVE)));

        // when
        PrincipalDetails principal =
                (PrincipalDetails) jwtUtil.getAuthentication(accessToken).getPrincipal();

        // then
        assertFalse(principal.isEnabled());
    }

    @Test
    @DisplayName("만료 토큰으로 복원한 인증 객체에는 비밀번호 등 자격 증명이 담기지 않는다")
    void getAuthenticationFromExpiredAccessToken_thenPrincipalHasNoCredentials() {
        // given
        String expiredToken = Jwts.builder()
                .claims(Map.of("userId", 1, "role", "STUDENT", "authRealm", "COMMON"))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(ZonedDateTime.now().minusSeconds(7200).toInstant()))
                .expiration(Date.from(ZonedDateTime.now().minusSeconds(3600).toInstant()))
                .signWith(Keys.hmacShaKeyFor(SECRET_KEY.getBytes(StandardCharsets.UTF_8)))
                .compact();
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member(UserRole.STUDENT, ActivationStatus.ACTIVE)));

        // when
        Authentication authentication = jwtUtil.getAuthenticationFromExpiredAccessToken(expiredToken);

        // then
        PrincipalDetails principal = (PrincipalDetails) authentication.getPrincipal();
        assertNull(principal.getPassword());
        assertNull(authentication.getCredentials());
        assertEquals(UserRole.STUDENT, principal.getRole());
        assertEquals(List.of("ROLE_STUDENT"), authorityNames(authentication));
    }

    private Member member(UserRole role, ActivationStatus activationStatus) {
        return Member.builder().id(1L).role(role).isActivated(activationStatus).build();
    }

    private static List<String> authorityNames(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }

    @Test
    @DisplayName("탈퇴 회원의 Refresh 토큰은 Redis에서 꺼내기 전에 거절해 회전하지 않는다")
    void rotateRefreshToken_WithdrawnMember_ThrowsRevoked() {
        // 1. Given
        String jti = UUID.randomUUID().toString();
        String refreshToken = buildAccessToken(jti);
        Member member = withdrawnMember();
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> jwtUtil.rotateRefreshToken(refreshToken));

        // 3. Then
        assertEquals(ErrorStatus.JWT_ACCESS_TOKEN_REVOKED, exception.getCode());
        verify(redisTemplate, never()).opsForValue();
        verify(redisTemplate, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    @Test
    @DisplayName("Redis 조회 중 예외가 발생하면 블랙리스트 판정을 통과시킨다(fail-open)")
    void assertNotBlacklisted_RedisFails_PassesThrough() {
        // 1. Given
        String jti = UUID.randomUUID().toString();
        String accessToken = buildAccessToken(jti);
        when(redisTemplate.hasKey("blacklist:" + jti)).thenThrow(new RedisConnectionFailureException("Redis 연결 실패"));

        // 2. When & Then
        assertDoesNotThrow(() -> jwtUtil.assertNotBlacklisted(accessToken));
        assertEquals(1.0, meterRegistry.counter("auth.blacklist.failopen").count());
    }

    @Test
    @DisplayName("Redis 조회가 정상이고 토큰이 블랙리스트에 있으면 여전히 차단한다")
    void assertNotBlacklisted_ActuallyBlacklisted_ThrowsException() {
        // 1. Given
        String jti = UUID.randomUUID().toString();
        String accessToken = buildAccessToken(jti);
        when(redisTemplate.hasKey("blacklist:" + jti)).thenReturn(true);

        // 2. When
        CustomAuthException exception =
                assertThrows(CustomAuthException.class, () -> jwtUtil.assertNotBlacklisted(accessToken));

        // 3. Then
        assertEquals(ErrorStatus.LOGOUT_USER, exception.getCode());
        assertEquals(0.0, meterRegistry.counter("auth.blacklist.failopen").count());
    }

    @Test
    @DisplayName("회원 단위 Access 토큰 무효화 시 access/backoffice 유효 시간 중 큰 값을 TTL로 사용한다")
    void revokeAllAccessTokensSince_UsesLongerValidSecondsAsTtl() {
        // 1. Given
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // 2. When
        jwtUtil.revokeAllAccessTokensSince(MEMBER_ID);

        // 3. Then
        verify(valueOperations).set(eq(REVOKED_BEFORE_KEY), anyString(), eq(3600L), eq(TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("강제 탈퇴로 무효화된 시점 이전에 발급된 Access 토큰은 assertNotRevoked에서 거부된다")
    void assertNotRevoked_TokenIssuedBeforeRevocation_ThrowsException() {
        // 1. Given
        Claims claims = claimsIssuedAt(1_000_000L);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(REVOKED_BEFORE_KEY)).thenReturn("2000000");

        // 2. When
        CustomAuthException exception = assertThrows(CustomAuthException.class, () -> jwtUtil.assertNotRevoked(claims));

        // 3. Then
        assertEquals(ErrorStatus.JWT_ACCESS_TOKEN_REVOKED, exception.getCode());
    }

    @Test
    @DisplayName("무효화 시점 이후 발급된 Access 토큰은 assertNotRevoked를 통과한다")
    void assertNotRevoked_TokenIssuedAfterRevocation_Passes() {
        // 1. Given
        Claims claims = claimsIssuedAt(3_000_000L);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(REVOKED_BEFORE_KEY)).thenReturn("2000000");

        // 2. When & Then
        assertDoesNotThrow(() -> jwtUtil.assertNotRevoked(claims));
    }

    @Test
    @DisplayName("무효화된 적 없는 회원의 토큰은 assertNotRevoked를 통과한다")
    void assertNotRevoked_NeverRevoked_Passes() {
        // 1. Given
        Claims claims = claimsWithMemberId();
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(REVOKED_BEFORE_KEY)).thenReturn(null);

        // 2. When & Then
        assertDoesNotThrow(() -> jwtUtil.assertNotRevoked(claims));
    }

    @Test
    @DisplayName("Redis 장애 시 assertNotRevoked는 fail-open으로 정상 요청을 통과시킨다")
    void assertNotRevoked_RedisFailure_FailsOpen() {
        // 1. Given
        Claims claims = mock(Claims.class);
        when(claims.get("userId")).thenReturn(MEMBER_ID.intValue());
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(REVOKED_BEFORE_KEY)).thenThrow(new RedisConnectionFailureException("Redis 연결 실패"));

        // 2. When & Then
        assertDoesNotThrow(() -> jwtUtil.assertNotRevoked(claims));
    }
}
