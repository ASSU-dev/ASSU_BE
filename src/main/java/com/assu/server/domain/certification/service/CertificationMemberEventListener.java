package com.assu.server.domain.certification.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.certification.repository.AssociateCertificationRepository;
import com.assu.server.domain.certification.repository.QRCertificationRepository;
import com.assu.server.domain.common.enums.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class CertificationMemberEventListener {

    private final QRCertificationRepository qrCertificationRepository;
    private final AssociateCertificationRepository associateCertificationRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void anonymizeCertifications(MemberHardDeletionEvent event) {
        if (event.role() == UserRole.STUDENT) {
            qrCertificationRepository.anonymizeStudentByStudentId(event.memberId());
            associateCertificationRepository.anonymizeStudentByStudentId(event.memberId());
        } else if (event.role() == UserRole.PARTNER) {
            associateCertificationRepository.anonymizePartnerByPartnerId(event.memberId());
        }
    }
}
