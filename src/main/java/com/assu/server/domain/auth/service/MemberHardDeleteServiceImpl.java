package com.assu.server.domain.auth.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.auth.repository.CommonAuthRepository;
import com.assu.server.domain.auth.repository.SSUAuthRepository;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.infra.s3.S3FileCleaner;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberHardDeleteServiceImpl implements MemberHardDeleteService {

    private final MemberRepository memberRepository;
    private final SSUAuthRepository ssuAuthRepository;
    private final CommonAuthRepository commonAuthRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final S3FileCleaner s3FileCleaner;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean hardDeleteMember(Long memberId, LocalDateTime deletedBefore) {
        Member member = memberRepository
                .findWithLockById(memberId)
                .orElseThrow(() -> new GeneralException(
                        ErrorStatus._INTERNAL_SERVER_ERROR, "삭제 대상 회원을 찾을 수 없습니다. memberId=" + memberId));

        // 대상 목록 조회 후 로그인·재가입으로 복구됐을 수 있으므로 락을 잡은 상태에서 다시 확인한다
        if (!member.isWithdrawn() || !member.getDeletedAt().isBefore(deletedBefore)) {
            log.info("탈퇴 회원 하드 삭제 스킵: 삭제 대상 조회 이후 복구됨. memberId={}", memberId);
            return false;
        }

        deleteMemberWithRelatedData(member);
        return true;
    }

    // 백오피스 즉시 삭제용: 유예 기간 확인 없이 호출자 트랜잭션 안에서 탈퇴 처리와 함께 커밋/롤백된다
    @Override
    @Transactional
    public void hardDeleteImmediately(Long memberId) {
        Member member = memberRepository
                .findWithLockById(memberId)
                .orElseThrow(() -> new GeneralException(
                        ErrorStatus._INTERNAL_SERVER_ERROR, "삭제 대상 회원을 찾을 수 없습니다. memberId=" + memberId));
        if (member.getRole() == UserRole.BACKOFFICE) {
            throw new GeneralException(ErrorStatus._INTERNAL_SERVER_ERROR, "백오피스 계정은 삭제할 수 없습니다. memberId=" + memberId);
        }
        if (!member.isWithdrawn()) {
            throw new GeneralException(
                    ErrorStatus._INTERNAL_SERVER_ERROR, "탈퇴 처리되지 않은 회원은 즉시 삭제할 수 없습니다. memberId=" + memberId);
        }
        deleteMemberWithRelatedData(member);
    }

    // 각 도메인이 같은 트랜잭션에서 자기 데이터를 정리한 뒤, FK로 참조되는 인증 정보와 member를 지운다
    private void deleteMemberWithRelatedData(Member member) {
        Long memberId = member.getId();
        String profileImageKey = member.getProfileUrl();

        eventPublisher.publishEvent(new MemberHardDeletionEvent(memberId, member.getRole()));

        ssuAuthRepository.findById(memberId).ifPresent(ssuAuthRepository::delete);
        commonAuthRepository.findById(memberId).ifPresent(commonAuthRepository::delete);
        memberRepository.delete(member);
        s3FileCleaner.deleteAfterCommit(profileImageKey == null ? List.of() : List.of(profileImageKey));
        log.info("탈퇴 회원 하드 삭제 완료: memberId={}, role={}", memberId, member.getRole());
    }
}
