package com.assu.server.domain.student.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.StampEventApplicantRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import com.assu.server.domain.student.repository.UserPaperRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class StudentMemberEventListener {

    private final StudentRepository studentRepository;
    private final PartnershipUsageRepository partnershipUsageRepository;
    private final UserPaperRepository userPaperRepository;
    private final StampEventApplicantRepository stampEventApplicantRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void cleanUpStudentRecords(MemberHardDeletionEvent event) {
        if (event.role() != UserRole.STUDENT) {
            return;
        }
        partnershipUsageRepository.anonymizeStudentByStudentId(event.memberId());
        userPaperRepository.deleteAllByStudentId(event.memberId());
        stampEventApplicantRepository.deleteAllByStudentId(event.memberId());
    }

    @EventListener
    @Order(MemberHardDeletionEvent.DELETE_PROFILE)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteProfile(MemberHardDeletionEvent event) {
        studentRepository.findById(event.memberId()).ifPresent(studentRepository::delete);
    }
}
