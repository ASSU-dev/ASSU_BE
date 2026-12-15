package com.assu.server.domain.admin.service;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.admin.repository.StudentAdminRepository;
import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.infra.s3.S3FileCleaner;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AdminMemberEventListener {

    private final AdminRepository adminRepository;
    private final StudentAdminRepository studentAdminRepository;
    private final S3FileCleaner s3FileCleaner;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void cleanUpStudentAdminMappings(MemberHardDeletionEvent event) {
        if (event.role() == UserRole.STUDENT) {
            studentAdminRepository.anonymizeStudentByStudentId(event.memberId());
        } else if (event.role() == UserRole.ADMIN) {
            studentAdminRepository.deleteAllByAdminId(event.memberId());
        }
    }

    @EventListener
    @Order(MemberHardDeletionEvent.DELETE_PROFILE)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteProfile(MemberHardDeletionEvent event) {
        adminRepository.findById(event.memberId()).ifPresent(this::delete);
    }

    private void delete(Admin admin) {
        String signImageKey = admin.getSignImageUrl();
        adminRepository.delete(admin);
        s3FileCleaner.deleteAfterCommit(signImageKey == null ? List.of() : List.of(signImageKey));
    }
}
