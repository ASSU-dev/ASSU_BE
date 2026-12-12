package com.assu.server.domain.certification.service;

import com.assu.server.domain.certification.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.certification.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.notification.service.NotificationCommandService;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partnership.entity.Paper;
import com.assu.server.domain.partnership.entity.PaperContent;
import com.assu.server.domain.partnership.repository.PaperContentRepository;
import com.assu.server.domain.store.entity.Store;
import com.assu.server.domain.store.repository.StoreRepository;
import com.assu.server.domain.student.entity.PartnershipUsage;
import com.assu.server.domain.student.entity.Student;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.service.StudentService;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PartnershipUsageRecordServiceImpl implements PartnershipUsageRecordService {

    private final PaperContentRepository contentRepository;
    private final StoreRepository storeRepository;
    private final CertificationService certificationService;
    private final StudentRepository studentRepository;
    private final StudentService studentService;
    private final PartnershipUsageRepository partnershipUsageRepository;
    private final NotificationCommandService notificationService;

    @Override
    @Transactional
    public PartnershipUsageResponseDTO recordPartnershipUsage(PartnershipFinalRequestDTO dto, Member member) {
        PaperContent content = contentRepository
                .findById(dto.contentId())
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_CONTENT));
        Paper paper = content.getPaper();
        if (paper.getStore() == null || !paper.getStore().getId().equals(dto.storeId())) {
            throw new GeneralException(ErrorStatus.NO_SUCH_CONTENT);
        }
        Store store = storeRepository
                .findById(dto.storeId())
                .orElseThrow(() -> new GeneralException(ErrorStatus.NO_SUCH_STORE));

        // 클라이언트가 보낸 userIds 대신 서버의 인증 기록으로 참여자를 정하고, 인증 한 건당 한 번만 기록한다
        List<Long> participantIds = certificationService.claimCertifiedParticipants(
                member.getId(), dto.storeId(), dto.sessionId(), dto.userIds());
        if (participantIds.isEmpty()) {
            return PartnershipUsageResponseDTO.of(false);
        }

        List<Student> studentsToUpdate = studentRepository.findAllById(participantIds);

        boolean isRequesterStamped = false;
        List<PartnershipUsage> usages = new ArrayList<>();
        for (Student student : studentsToUpdate) {
            boolean isStamped = studentService.addStampIfNotStampedToday(student.getId());
            if (student.getId().equals(member.getId())) {
                isRequesterStamped = isStamped;
            }
            usages.add(dto.toPartnershipUsage(student, paper.getId()));
        }

        partnershipUsageRepository.saveAll(usages);
        Partner partner = store.getPartner();
        Long partnerId = partner.getId();
        notificationService.sendOrder(partnerId, 0L, dto.tableNumber(), dto.partnershipContent());
        return PartnershipUsageResponseDTO.of(isRequesterStamped);
    }
}
