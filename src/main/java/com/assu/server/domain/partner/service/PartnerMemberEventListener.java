package com.assu.server.domain.partner.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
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
public class PartnerMemberEventListener {

    private final PartnerRepository partnerRepository;
    private final S3FileCleaner s3FileCleaner;

    @EventListener
    @Order(MemberHardDeletionEvent.DELETE_PROFILE)
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteProfile(MemberHardDeletionEvent event) {
        partnerRepository.findById(event.memberId()).ifPresent(this::delete);
    }

    private void delete(Partner partner) {
        String licenseKey = partner.getLicenseUrl();
        partnerRepository.delete(partner);
        s3FileCleaner.deleteAfterCommit(licenseKey == null ? List.of() : List.of(licenseKey));
    }
}
