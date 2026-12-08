package com.assu.server.domain.auth.security.provider;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.auth.entity.enums.AuthRealm;
import com.assu.server.domain.auth.security.adapter.RealmAuthAdapter;
import com.assu.server.domain.auth.security.token.LoginUsernamePasswordAuthenticationToken;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

class RoutingAuthenticationProviderTest {

    private static final String EMAIL = "missing@assu.com";
    private static final String PASSWORD = "password123!";

    private RealmAuthAdapter adapter;
    private PasswordEncoder passwordEncoder;
    private RoutingAuthenticationProvider provider;

    @BeforeEach
    void setUp() {
        adapter = mock(RealmAuthAdapter.class);
        passwordEncoder = mock(PasswordEncoder.class);
        when(adapter.supports(AuthRealm.COMMON)).thenReturn(true);
        when(adapter.passwordEncoder()).thenReturn(passwordEncoder);
        when(passwordEncoder.encode(anyString())).thenReturn("dummy-hash");
        when(adapter.loadUserDetails(EMAIL)).thenThrow(new UsernameNotFoundException("User not found"));
        provider = new RoutingAuthenticationProvider(List.of(adapter));
    }

    @Test
    void authenticate_whenEmailNotRegistered_thenFailsLikeWrongPassword() {
        // when & then
        assertThatThrownBy(() -> provider.authenticate(
                        new LoginUsernamePasswordAuthenticationToken(AuthRealm.COMMON, EMAIL, PASSWORD)))
                .isExactlyInstanceOf(BadCredentialsException.class);
    }

    @Test
    void authenticate_whenEmailNotRegistered_thenStillComparesPasswordHash() {
        // when
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> provider.authenticate(
                            new LoginUsernamePasswordAuthenticationToken(AuthRealm.COMMON, EMAIL, PASSWORD)))
                    .isInstanceOf(BadCredentialsException.class);
        }

        // then
        verify(passwordEncoder, times(2)).matches(PASSWORD, "dummy-hash");
        verify(passwordEncoder, times(1)).encode(anyString());
    }
}
