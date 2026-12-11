package com.assu.server.domain.partnership.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.auth.event.MemberRestoredEvent;
import com.assu.server.domain.auth.event.MemberWithdrawnEvent;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.partnership.repository.GoodsRepository;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.UserPaperRepository;
import com.assu.server.infra.s3.S3FileCleaner;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PartnershipMemberEventListener {

    private static final List<ActivationStatus> DEACTIVATION_TARGETS =
            List.of(ActivationStatus.ACTIVE, ActivationStatus.SUSPEND, ActivationStatus.BLANK);

    private final PaperRepository paperRepository;
    private final PaperContentRepository paperContentRepository;
    private final GoodsRepository goodsRepository;
    private final UserPaperRepository userPaperRepository;
    private final PartnershipUsageRepository partnershipUsageRepository;
    private final S3FileCleaner s3FileCleaner;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void deactivatePapers(MemberWithdrawnEvent event) {
        if (event.role() == UserRole.PARTNER) {
            paperRepository.deactivateByPartnerWithdrawal(
                    event.memberId(), DEACTIVATION_TARGETS, ActivationStatus.INACTIVE);
        } else if (event.role() == UserRole.ADMIN) {
            paperRepository.deactivateByAdminWithdrawal(
                    event.memberId(), DEACTIVATION_TARGETS, ActivationStatus.INACTIVE);
        }
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void restorePapers(MemberRestoredEvent event) {
        if (event.role() == UserRole.PARTNER) {
            paperRepository.restoreByPartnerRestoration(
                    event.memberId(), LocalDate.now(), ActivationStatus.ACTIVE, ActivationStatus.INACTIVE);
        } else if (event.role() == UserRole.ADMIN) {
            paperRepository.restoreByAdminRestoration(
                    event.memberId(), LocalDate.now(), ActivationStatus.ACTIVE, ActivationStatus.INACTIVE);
        }
    }

    @EventListener
    @Order(MemberHardDeletionEvent.DETACH_PARTNERSHIPS)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deletePapers(MemberHardDeletionEvent event) {
        Long memberId = event.memberId();
        if (event.role() == UserRole.ADMIN) {
            deletePapers(
                    paperRepository.findIdsByAdminId(memberId),
                    keptIds -> paperRepository.detachDeletedAdmin(keptIds, ActivationStatus.INACTIVE));
        } else if (event.role() == UserRole.PARTNER) {
            deletePapers(
                    paperRepository.findIdsByPartnerParty(memberId),
                    keptIds -> paperRepository.detachDeletedPartner(keptIds, ActivationStatus.INACTIVE));
        }
    }

    // 학생 사용 이력은 제휴를 거쳐 매장을 찾으므로, 이력이 있는 제휴는 탈퇴 당사자 연결만 끊고 비활성 상태로 남긴다
    private void deletePapers(List<Long> paperIds, Consumer<List<Long>> detachDeletedParty) {
        if (paperIds.isEmpty()) {
            return;
        }
        List<String> contractImageKeys = paperRepository.findContractImageKeysByIdIn(paperIds);
        userPaperRepository.deleteAllByPaperIdIn(paperIds);

        Set<Long> keptIds = new HashSet<>(partnershipUsageRepository.findPaperIdsWithUsage(paperIds));
        List<Long> deletedIds =
                paperIds.stream().filter(id -> !keptIds.contains(id)).toList();

        if (!keptIds.isEmpty()) {
            detachDeletedParty.accept(List.copyOf(keptIds));
        }
        if (!deletedIds.isEmpty()) {
            goodsRepository.deleteAllByPaperIdIn(deletedIds);
            paperContentRepository.deleteAllByPaperIdIn(deletedIds);
            paperRepository.deleteAllByIdIn(deletedIds);
        }
        s3FileCleaner.deleteAfterCommit(contractImageKeys);
    }
}
