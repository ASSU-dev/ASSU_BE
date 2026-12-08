package com.assu.server.domain.auth.service;

import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.admin.repository.StudentAdminRepository;
import com.assu.server.domain.appreview.repository.AppReviewRepository;
import com.assu.server.domain.auth.repository.CommonAuthRepository;
import com.assu.server.domain.auth.repository.SSUAuthRepository;
import com.assu.server.domain.backoffice.repository.BackofficeUserRepository;
import com.assu.server.domain.certification.repository.AssociateCertificationRepository;
import com.assu.server.domain.certification.repository.QRCertificationRepository;
import com.assu.server.domain.chat.repository.BlockRepository;
import com.assu.server.domain.chat.repository.ChatRepository;
import com.assu.server.domain.chat.repository.MessageRepository;
import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.deviceToken.repository.DeviceTokenRepository;
import com.assu.server.domain.inquiry.repository.InquiryRepository;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.member.repository.MemberRepository;
import com.assu.server.domain.notification.repository.NotificationOutboxRepository;
import com.assu.server.domain.notification.repository.NotificationRepository;
import com.assu.server.domain.notification.repository.NotificationSettingRepository;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.partnership.repository.GoodsRepository;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.partnership.repository.PaperRepository;
import com.assu.server.domain.report.repository.ReportRepository;
import com.assu.server.domain.review.repository.ReviewRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StampEventApplicantRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.repository.UserPaperRepository;
import com.assu.server.domain.suggestion.repository.SuggestionRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import com.assu.server.infra.s3.AmazonS3Manager;
import com.assu.server.infra.s3.ImageCdnManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberHardDeleteServiceImpl implements MemberHardDeleteService {

    private final MemberRepository memberRepository;
    private final StoreRepository storeRepository;
    private final PaperRepository paperRepository;
    private final PaperContentRepository paperContentRepository;
    private final GoodsRepository goodsRepository;
    private final ChatRepository chatRepository;
    private final AppReviewRepository appReviewRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final InquiryRepository inquiryRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationOutboxRepository notificationOutboxRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final ReportRepository reportRepository;
    private final MessageRepository messageRepository;
    private final BlockRepository blockRepository;
    private final ReviewRepository reviewRepository;
    private final UserPaperRepository userPaperRepository;
    private final PartnershipUsageRepository partnershipUsageRepository;
    private final QRCertificationRepository qrCertificationRepository;
    private final AssociateCertificationRepository associateCertificationRepository;
    private final StudentAdminRepository studentAdminRepository;
    private final SuggestionRepository suggestionRepository;
    private final StampEventApplicantRepository stampEventApplicantRepository;
    private final StudentRepository studentRepository;
    private final AdminRepository adminRepository;
    private final PartnerRepository partnerRepository;
    private final BackofficeUserRepository backofficeUserRepository;
    private final SSUAuthRepository ssuAuthRepository;
    private final CommonAuthRepository commonAuthRepository;
    private final AmazonS3Manager amazonS3Manager;
    private final ImageCdnManager imageCdnManager;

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

    private void deleteMemberWithRelatedData(Member member) {
        Long memberId = member.getId();
        List<String> s3Keys = collectS3Keys(member);

        anonymizeMemberScopedRecords(memberId);

        if (member.getRole() == UserRole.STUDENT) {
            anonymizeAndDeleteStudentScopedRecords(memberId);
        } else if (member.getRole() == UserRole.ADMIN) {
            s3Keys.addAll(deleteAdminScopedRecords(memberId));
        } else if (member.getRole() == UserRole.PARTNER) {
            s3Keys.addAll(deletePartnerScopedRecords(memberId));
        }

        deleteProfileAndCredentials(memberId);
        memberRepository.delete(member);
        deleteS3FilesAfterCommit(memberId, s3Keys);
        log.info("탈퇴 회원 하드 삭제 완료: memberId={}, role={}", memberId, member.getRole());
    }

    private List<String> collectS3Keys(Member member) {
        List<String> keys = new ArrayList<>();
        keys.add(member.getProfileUrl());
        if (member.getRole() == UserRole.ADMIN) {
            adminRepository.findById(member.getId()).ifPresent(admin -> keys.add(admin.getSignImageUrl()));
        }
        if (member.getRole() == UserRole.PARTNER) {
            partnerRepository.findById(member.getId()).ifPresent(partner -> keys.add(partner.getLicenseUrl()));
        }
        keys.removeIf(key -> key == null || key.isBlank());
        return keys;
    }

    // 프로필·인증 정보가 member를 FK로 참조하므로 member보다 먼저 지운다
    private void deleteProfileAndCredentials(Long memberId) {
        studentRepository.findById(memberId).ifPresent(studentRepository::delete);
        adminRepository.findById(memberId).ifPresent(adminRepository::delete);
        partnerRepository.findById(memberId).ifPresent(partnerRepository::delete);
        backofficeUserRepository.findById(memberId).ifPresent(backofficeUserRepository::delete);
        ssuAuthRepository.findById(memberId).ifPresent(ssuAuthRepository::delete);
        commonAuthRepository.findById(memberId).ifPresent(commonAuthRepository::delete);
    }

    // 롤백되면 DB에는 남는데 파일만 사라지므로 커밋 후에 지운다
    private void deleteS3FilesAfterCommit(Long memberId, List<String> s3Keys) {
        if (s3Keys.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (String key : s3Keys) {
                    try {
                        amazonS3Manager.deleteFile(key);
                        imageCdnManager.invalidate(key);
                    } catch (RuntimeException e) {
                        log.warn("하드 삭제 후 S3 파일 삭제 실패: memberId={}, key={}", memberId, key, e);
                    }
                }
            }
        });
    }

    private void anonymizeMemberScopedRecords(Long memberId) {
        appReviewRepository.deleteAllByMemberId(memberId);
        inquiryRepository.deleteAllByMemberId(memberId);
        notificationOutboxRepository.deleteAllByReceiverId(memberId);
        notificationRepository.deleteAllByReceiverId(memberId);
        notificationSettingRepository.deleteAllByMemberId(memberId);
        deviceTokenRepository.deleteAllByMemberId(memberId);

        reportRepository.anonymizeReporterByMemberId(memberId);
        reportRepository.anonymizeReportedByMemberId(memberId);
        messageRepository.anonymizeSenderByMemberId(memberId);
        messageRepository.anonymizeReceiverByMemberId(memberId);
        blockRepository.anonymizeBlockerByMemberId(memberId);
        blockRepository.anonymizeBlockedByMemberId(memberId);
    }

    private void anonymizeAndDeleteStudentScopedRecords(Long studentId) {
        reviewRepository.anonymizeStudentByStudentId(studentId);
        partnershipUsageRepository.anonymizeStudentByStudentId(studentId);
        qrCertificationRepository.anonymizeStudentByStudentId(studentId);
        associateCertificationRepository.anonymizeStudentByStudentId(studentId);
        studentAdminRepository.anonymizeStudentByStudentId(studentId);

        userPaperRepository.deleteAllByStudentId(studentId);
        suggestionRepository.deleteAllByStudentId(studentId);
        stampEventApplicantRepository.deleteAllByStudentId(studentId);
    }

    private List<String> deleteAdminScopedRecords(Long adminId) {
        studentAdminRepository.deleteAllByAdminId(adminId);
        suggestionRepository.deleteAllByAdminId(adminId);

        messageRepository.deleteAllByRoomAdminId(adminId);
        chatRepository.deleteAllByAdminId(adminId);

        return deletePapers(
                paperRepository.findIdsByAdminId(adminId),
                keptIds -> paperRepository.detachDeletedAdmin(keptIds, ActivationStatus.INACTIVE));
    }

    private List<String> deletePartnerScopedRecords(Long partnerId) {
        // 가게 연결을 끊기 전에 조회해야 업체 소유 가게에 묶인 제휴까지 포함된다
        List<Long> paperIds = paperRepository.findIdsByPartnerParty(partnerId);
        List<String> contractImageKeys = deletePapers(
                paperIds, keptIds -> paperRepository.detachDeletedPartner(keptIds, ActivationStatus.INACTIVE));

        messageRepository.deleteAllByRoomPartnerId(partnerId);
        chatRepository.deleteAllByPartnerId(partnerId);

        reviewRepository.unlinkPartnerByPartnerId(partnerId);
        associateCertificationRepository.anonymizePartnerByPartnerId(partnerId);
        storeRepository.findByPartnerId(partnerId).ifPresent(Store::unlinkWithdrawnPartner);

        return contractImageKeys;
    }

    // 학생 사용 이력은 제휴를 거쳐 매장을 찾으므로, 이력이 있는 제휴는 탈퇴 당사자 연결만 끊고 비활성 상태로 남긴다
    private List<String> deletePapers(List<Long> paperIds, Consumer<List<Long>> detachDeletedParty) {
        if (paperIds.isEmpty()) {
            return List.of();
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
        return contractImageKeys;
    }
}
