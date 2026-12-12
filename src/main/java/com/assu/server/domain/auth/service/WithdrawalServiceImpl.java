package com.assu.server.domain.auth.service;

import com.assu.server.domain.auth.event.MemberRestoredEvent;
import com.assu.server.domain.auth.event.MemberWithdrawnEvent;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.security.jwt.JwtUtil;
import com.assu.server.domain.auth.service.profile.MemberPhoneReader;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import io.jsonwebtoken.Claims;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class WithdrawalServiceImpl implements WithdrawalService {

    private final MemberRepository memberRepository;
    private final JwtUtil jwtUtil;
    private final PhoneAuthService phoneAuthService;
    private final List<MemberPhoneReader> memberPhoneReaders;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void withdrawCurrentUser(String authorization) {
        String rawAccessToken = jwtUtil.getTokenFromHeader(authorization);

        Claims claims = jwtUtil.validateTokenOnlySignature(rawAccessToken);
        Long memberId = ((Number) claims.get("userId")).longValue();

        withdrawMember(memberId);

        jwtUtil.blacklistAccess(rawAccessToken);
    }

    @Override
    public void withdrawMember(Long memberId) {
        Member member = memberRepository
                .findById(memberId)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        withdrawMember(member);
    }

    @Override
    public void withdrawMember(Member member) {
        if (member.isWithdrawn()) {
            throw new CustomAuthException(ErrorStatus.MEMBER_ALREADY_WITHDRAWN);
        }

        member.withdraw();
        memberRepository.save(member);
        eventPublisher.publishEvent(new MemberWithdrawnEvent(member.getId(), member.getRole()));

        jwtUtil.removeAllRefreshTokens(member.getId());
        jwtUtil.revokeAllAccessTokensSince(member.getId());
    }

    @Override
    public void restoreMember(Member member) {
        // 탈퇴 기간 중 다른 회원이 같은 번호로 가입했을 수 있다
        String phoneNum = resolvePhoneNum(member);
        if (phoneNum != null) {
            phoneAuthService.assertPhoneNotInUse(phoneNum);
        }

        member.restore();
        memberRepository.save(member);
        eventPublisher.publishEvent(new MemberRestoredEvent(member.getId(), member.getRole()));
    }

    private String resolvePhoneNum(Member member) {
        return memberPhoneReaders.stream()
                .filter(reader -> reader.role() == member.getRole())
                .findFirst()
                .flatMap(reader -> reader.findPhoneNum(member.getId()))
                .orElse(null);
    }
}
