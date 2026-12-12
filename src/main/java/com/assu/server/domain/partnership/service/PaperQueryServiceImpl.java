package com.assu.server.domain.partnership.service;

import com.assu.server.domain.common.enums.ActivationStatus;
import com.assu.server.domain.partnership.repository.PaperRepository;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaperQueryServiceImpl implements PaperQueryService {

    private final PaperRepository paperRepository;

    /**
     * paper 상태를 업데이트하는 메서드 (ACTIVE -> INACTIVE)
     */
    @Override
    @Transactional
    public void updatePaperStatus() {
        LocalDate today = LocalDate.now();
        paperRepository.updatePaperStatus(today, ActivationStatus.INACTIVE, ActivationStatus.ACTIVE);
    }
}
