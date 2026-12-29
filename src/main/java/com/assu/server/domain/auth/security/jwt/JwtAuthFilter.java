package com.assu.server.domain.auth.security.jwt;

import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.security.SecurityErrorResponseWriter;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
@Component
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    @Value("${jwt.header}")
    private String jwtHeader;

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    private static final AntPathMatcher PATH = new AntPathMatcher();
    private static final String[] WHITELIST = {
        "/v3/api-docs/**",
        "/swagger-ui/**",
        "/swagger-ui.html",
        "/swagger-resources/**",
        "/webjars/**",
        "/auth/phone-verification/check-and-send",
        "/auth/phone-verification/verify",
        "/auth/email-verification/check",
        "/auth/students/signup",
        "/auth/partners/signup",
        "/auth/admins/signup",
        "/auth/commons/login",
        "/auth/backoffice/login",
        "/auth/students/login",
        "/auth/tokens/refresh",
        "/auth/backoffice/tokens/refresh",
        "/auth/students/ssu-verify",
        "/actuator/**",
    };

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;
        if (PATH.match("/auth/tokens/refresh", uri) || PATH.match("/auth/backoffice/tokens/refresh", uri)) return false;
        for (String p : WHITELIST) if (PATH.match(p, uri)) return true;
        return false;
    }

    private static void requireBearerAuthorizationHeader(String authorizationHeader) {
        if (authorizationHeader == null) {
            throw new CustomAuthException(ErrorStatus.JWT_TOKEN_NOT_RECEIVED);
        }
        if (!authorizationHeader.startsWith("Bearer ")) {
            throw new CustomAuthException(ErrorStatus.JWT_TOKEN_OUT_OF_FORM);
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String authorizationHeader = request.getHeader(jwtHeader);
        String requestUri = request.getRequestURI();

        if (PATH.match("/auth/tokens/refresh", requestUri)
                || PATH.match("/auth/backoffice/tokens/refresh", requestUri)) {
            handleRefresh(request, response, chain, authorizationHeader, requestUri);
            return;
        }

        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }

        try {
            String accessToken = jwtUtil.getTokenFromHeader(authorizationHeader);
            jwtUtil.assertNotBlacklisted(accessToken);
            Claims claims = jwtUtil.validateToken(accessToken);
            jwtUtil.assertTokenType(claims, JwtUtil.ACCESS_TOKEN_TYPE);
            jwtUtil.assertNotRevoked(claims);
            assertAudienceForRequest(requestUri, claims);

            Authentication authentication = jwtUtil.getAuthentication(accessToken);
            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.debug("[AUTH_CHAIN] stage=jwt-filter result=validated uri={}", requestUri);
            chain.doFilter(request, response);
        } catch (CustomAuthException exception) {
            SecurityErrorResponseWriter.write(response, objectMapper, exception.getErrorReasonHttpStatus());
        } catch (Exception exception) {
            log.error("인증 과정 중, 예상치 못한 예외 발생: {}", exception.getMessage(), exception);
            SecurityErrorResponseWriter.write(
                    response, objectMapper, ErrorStatus.AUTHORIZATION_EXCEPTION.getReasonHttpStatus());
        }
    }

    private void handleRefresh(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain,
            String authorizationHeader,
            String requestUri)
            throws ServletException, IOException {
        String refreshToken = request.getHeader("RefreshToken");
        try {
            requireBearerAuthorizationHeader(authorizationHeader);
            if (refreshToken == null) {
                throw new CustomAuthException(ErrorStatus.JWT_TOKEN_NOT_RECEIVED);
            }

            String accessToken = jwtUtil.getTokenFromHeader(authorizationHeader);
            Claims accessClaims = jwtUtil.validateTokenOnlySignature(accessToken);
            jwtUtil.assertTokenType(accessClaims, JwtUtil.ACCESS_TOKEN_TYPE);
            jwtUtil.assertNotBlacklisted(accessToken);

            jwtUtil.validateRefreshToken(refreshToken);
            Claims refreshClaims = jwtUtil.validateTokenOnlySignature(refreshToken);
            jwtUtil.assertTokenType(refreshClaims, JwtUtil.REFRESH_TOKEN_TYPE);
            // 다른 사람의 Access 토큰과 짝지어 탈취한 RT를 쓰지 못하게 한다
            if (!Objects.equals(accessClaims.get("userId"), refreshClaims.get("userId"))) {
                throw new CustomAuthException(ErrorStatus.REFRESH_TOKEN_NOT_EQUAL);
            }

            boolean backofficeRefresh = PATH.match("/auth/backoffice/tokens/refresh", requestUri);
            if (backofficeRefresh) {
                jwtUtil.assertAudience(refreshClaims, JwtUtil.AUD_BACKOFFICE);
                jwtUtil.assertAudience(accessClaims, JwtUtil.AUD_BACKOFFICE);
            } else {
                jwtUtil.assertAudience(refreshClaims, JwtUtil.AUD_APP);
                jwtUtil.assertAudience(accessClaims, JwtUtil.AUD_APP);
            }

            Authentication authentication = jwtUtil.getAuthenticationFromExpiredAccessToken(accessToken);
            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.debug("[AUTH_CHAIN] stage=jwt-refresh result=validated uri={}", requestUri);
            chain.doFilter(request, response);
        } catch (CustomAuthException exception) {
            meterRegistry
                    .counter(
                            "auth.refresh.rotate",
                            "result",
                            "failure",
                            "stage",
                            "filter",
                            "reason",
                            exception.getErrorReasonHttpStatus().getCode())
                    .increment();
            SecurityErrorResponseWriter.write(response, objectMapper, exception.getErrorReasonHttpStatus());
        } catch (Exception exception) {
            log.error("인증 과정 중, 예상치 못한 예외 발생: {}", exception.getMessage(), exception);
            SecurityErrorResponseWriter.write(
                    response, objectMapper, ErrorStatus.AUTHORIZATION_EXCEPTION.getReasonHttpStatus());
        }
    }

    private void assertAudienceForRequest(String requestUri, Claims claims) {
        if (PATH.match("/backoffice/**", requestUri) || PATH.match("/auth/backoffice/**", requestUri)) {
            jwtUtil.assertAudience(claims, JwtUtil.AUD_BACKOFFICE);
            return;
        }
        jwtUtil.assertAudience(claims, JwtUtil.AUD_APP);
    }
}
