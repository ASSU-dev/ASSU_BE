package com.assu.server.domain.auth.security.provider;

import com.assu.server.domain.auth.entity.enums.AuthRealm;
import com.assu.server.domain.auth.security.adapter.RealmAuthAdapter;
import com.assu.server.domain.auth.security.token.LoginUsernamePasswordAuthenticationToken;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.AbstractUserDetailsAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RoutingAuthenticationProvider extends AbstractUserDetailsAuthenticationProvider {

    private static final String USER_NOT_FOUND_PASSWORD = "userNotFoundPassword";

    private final List<RealmAuthAdapter> adapters;
    private final Map<AuthRealm, String> userNotFoundPasswordHashes = new ConcurrentHashMap<>();

    @Override
    public boolean supports(Class<?> authentication) {
        return LoginUsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private AuthRealm resolveRealm(Authentication auth) {
        if (auth instanceof LoginUsernamePasswordAuthenticationToken)
            return ((LoginUsernamePasswordAuthenticationToken) auth).getRealm();
        throw new GeneralException(
                ErrorStatus._INTERNAL_SERVER_ERROR, "Unsupported authentication token: " + auth.getClass());
    }

    private RealmAuthAdapter pickAdapter(AuthRealm realm) {
        return adapters.stream()
                .filter(a -> a.supports(realm))
                .findFirst()
                .orElseThrow(() ->
                        new GeneralException(ErrorStatus._INTERNAL_SERVER_ERROR, "No adapter for realm: " + realm));
    }

    @Override
    protected void additionalAuthenticationChecks(
            UserDetails userDetails, UsernamePasswordAuthenticationToken authentication)
            throws AuthenticationException {

        AuthRealm realm = resolveRealm(authentication);
        RealmAuthAdapter adapter = pickAdapter(realm);

        String presented = (authentication.getCredentials() != null)
                ? authentication.getCredentials().toString()
                : null;

        if (presented == null || !adapter.passwordEncoder().matches(presented, userDetails.getPassword())) {
            log.debug("[AUTH_CHAIN] stage=provider-credentials realm={} result=mismatch", realm);
            throw new BadCredentialsException("Bad credentials");
        }
        log.debug("[AUTH_CHAIN] stage=provider-credentials realm={} result=matched", realm);
    }

    @Override
    protected UserDetails retrieveUser(String username, UsernamePasswordAuthenticationToken authentication)
            throws AuthenticationException {

        AuthRealm realm = resolveRealm(authentication);
        RealmAuthAdapter adapter = pickAdapter(realm);
        log.debug(
                "[AUTH_CHAIN] stage=provider-route realm={} adapter={}",
                realm,
                adapter.getClass().getSimpleName());
        try {
            return adapter.loadUserDetails(username);
        } catch (UsernameNotFoundException exception) {
            mitigateAgainstTimingAttack(realm, adapter, authentication);
            throw exception;
        }
    }

    // 계정이 없을 때도 비밀번호 해시 비교 시간을 들여 응답 시간으로 가입 여부를 알 수 없게 한다
    private void mitigateAgainstTimingAttack(
            AuthRealm realm, RealmAuthAdapter adapter, UsernamePasswordAuthenticationToken authentication) {
        if (authentication.getCredentials() == null) {
            return;
        }
        String dummyHash = userNotFoundPasswordHashes.computeIfAbsent(
                realm, key -> adapter.passwordEncoder().encode(USER_NOT_FOUND_PASSWORD));
        adapter.passwordEncoder().matches(authentication.getCredentials().toString(), dummyHash);
    }
}
