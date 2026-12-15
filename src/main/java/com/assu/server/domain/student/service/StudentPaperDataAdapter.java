package com.assu.server.domain.student.service;

import com.assu.server.domain.partnership.service.PaperStudentDataPort;
import com.assu.server.domain.student.repository.PartnershipUsageRepository;
import com.assu.server.domain.student.repository.UserPaperRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StudentPaperDataAdapter implements PaperStudentDataPort {

    private final UserPaperRepository userPaperRepository;
    private final PartnershipUsageRepository partnershipUsageRepository;

    @Override
    public void deleteSavedPapers(List<Long> paperIds) {
        userPaperRepository.deleteAllByPaperIdIn(paperIds);
    }

    @Override
    public List<Long> findPaperIdsWithUsage(List<Long> paperIds) {
        return partnershipUsageRepository.findPaperIdsWithUsage(paperIds);
    }
}
