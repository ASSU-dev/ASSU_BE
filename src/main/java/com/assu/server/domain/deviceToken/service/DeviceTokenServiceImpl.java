package com.assu.server.domain.deviceToken.service;

import com.assu.server.domain.deviceToken.entity.DeviceToken;
import com.assu.server.domain.deviceToken.repository.DeviceTokenRepository;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import com.assu.server.global.exception.GeneralException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
@RequiredArgsConstructor
public class DeviceTokenServiceImpl implements DeviceTokenService {
    private final DeviceTokenRepository deviceTokenRepository;
    private final MemberRepository memberRepository;
    private final MeterRegistry meterRegistry;

    @Override
    public Long register(String token, Long memberId) {
        Member member = memberRepository
                .findMemberById(memberId)
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_MEMBER));

        // 1) 같은 회원 + 같은 토큰 → 활성화만 복구
        Optional<DeviceToken> sameTokenOpt = deviceTokenRepository.findByMemberIdAndToken(memberId, token);

        if (sameTokenOpt.isPresent()) {
            DeviceToken exist = sameTokenOpt.get();
            exist.activate();
            return exist.getId();
        }

        // 2) 같은 회원 + 다른 토큰 → 기존 활성 토큰 비활성화
        List<DeviceToken> activeTokens = deviceTokenRepository.findAllByMemberIdAndActiveTrue(memberId);

        for (DeviceToken deviceToken : activeTokens) {
            deviceToken.deactivate();
        }

        // 3) 신규 토큰 저장
        DeviceToken newToken =
                DeviceToken.builder().member(member).token(token).active(true).build();

        deviceTokenRepository.save(newToken);
        incrementAfterCommit(meterRegistry.counter("device.token.registered"));
        return newToken.getId();
    }

    @Override
    public void unregister(Long tokenId, Long memberId) {
        deviceTokenRepository
                .findById(tokenId)
                .ifPresentOrElse(
                        deviceToken -> {
                            if (!deviceToken.getMember().getId().equals(memberId)) {
                                throw new DatabaseException(ErrorStatus.DEVICE_TOKEN_NOT_OWNED);
                            }
                            deviceToken.deactivate();
                            incrementAfterCommit(meterRegistry.counter("device.token.deleted"));
                        },
                        () -> {
                            throw new DatabaseException(ErrorStatus.DEVICE_TOKEN_NOT_FOUND);
                        });
    }

    private void incrementAfterCommit(Counter counter) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            counter.increment();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                counter.increment();
            }
        });
    }

    @Override
    public void deactivateTokens(List<String> invalidTokens) {
        List<DeviceToken> invalidEntities = deviceTokenRepository.findAllByTokenIn(invalidTokens);
        invalidEntities.forEach(DeviceToken::deactivate);
    }
}
