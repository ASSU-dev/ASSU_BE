package com.assu.server.domain.auth.security.adapter;

import com.assu.server.domain.auth.entity.enums.AuthRealm;
import com.assu.server.domain.auth.entity.CommonAuth;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.repository.CommonAuthRepository;
import com.assu.server.domain.auth.security.userdetails.CommonUserDetails;
import com.assu.server.domain.auth.service.WithdrawalService;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class CommonAuthAdapter implements RealmAuthAdapter {

    private final CommonAuthRepository commonAuthRepository;
    private final WithdrawalService withdrawalService;
    private final PasswordEncoder passwordEncoder;

    @Override
    public boolean supports(AuthRealm realm) {
        return realm == AuthRealm.COMMON;
    }

    @Override
    public UserDetails loadUserDetails(String email) {
        // 이메일·학번은 개인정보라 로그에 남기지 않는다. 요청 단위 추적은 reqId로 한다
        CommonAuth ca = commonAuthRepository.findByEmail(email)
                .orElseThrow(() -> {
                    log.debug("[AUTH_CHAIN] stage=adapter-load realm=COMMON result=not-found");
                    // 가입 여부가 드러나지 않도록 Spring Security가 비밀번호 오류와 같은 응답으로 바꾸는 예외를 던진다
                    return new UsernameNotFoundException("User not found");
                });
        log.debug("[AUTH_CHAIN] stage=adapter-load realm=COMMON result=found status={}",
                ca.getMember().getIsActivated());
        var m = ca.getMember();
        // SUSPEND는 비밀번호 검증 이후에 차단해야 하므로(이메일 열거 방지) enabled로 둔다
        boolean enabled = m.getIsActivated() == ActivationStatus.ACTIVE
                || m.getIsActivated() == ActivationStatus.SUSPEND;
        String authority = "ROLE_" + m.getRole().name();

        return new CommonUserDetails(
                ca.getEmail(),
                ca.getHashedPassword(), // BCrypt 해시
                enabled,
                List.of(new SimpleGrantedAuthority(authority)),
                m.getIsActivated(),
                m.getRole()
        );
    }

    @Override
    public Member loadMember(String email) {
        Member member = commonAuthRepository.findByEmail(email)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER))
                .getMember();

        CommonAuth commonAuth = member.getCommonAuth();
        commonAuth.setLastLoginAt(LocalDateTime.now());
        commonAuthRepository.save(commonAuth);

        if (member.isWithdrawn()) {
            withdrawalService.restoreMember(member);
        }

        return member;
    }

    @Override
    public void registerCredentials(Member member, String email, String rawPassword) {
        if (commonAuthRepository.existsByEmail(email)) {
            throw new CustomAuthException(ErrorStatus.EXISTED_EMAIL);
        }
        String hash = passwordEncoder.encode(rawPassword);
        CommonAuth commonAuth = CommonAuth.builder()
                .member(member)
                .email(email)
                .hashedPassword(hash)
                .lastLoginAt(LocalDateTime.now())
                .build();
        commonAuthRepository.save(commonAuth);
        member.setCommonAuth(commonAuth);
    }

    @Override
    public PasswordEncoder passwordEncoder() {
        return passwordEncoder;
    }

    @Override
    public String authRealmValue() {
        return "COMMON";
    }
}
