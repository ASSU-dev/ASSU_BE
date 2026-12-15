package com.assu.server.domain.report.service;

import com.assu.server.domain.auth.event.MemberHardDeletionEvent;
import com.assu.server.domain.report.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ReportMemberEventListener {

    private final ReportRepository reportRepository;

    @EventListener
    @Order(MemberHardDeletionEvent.CLEAN_UP_RELATED_DATA)
    @Transactional(propagation = Propagation.MANDATORY)
    public void anonymizeReports(MemberHardDeletionEvent event) {
        reportRepository.anonymizeReporterByMemberId(event.memberId());
        reportRepository.anonymizeReportedByMemberId(event.memberId());
    }
}
