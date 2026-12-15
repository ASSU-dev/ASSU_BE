package com.assu.server.domain.partnership.service;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.partnership.dto.PartnerResponseDTO;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.DatabaseException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminRecommendServiceImpl implements AdminRecommendService {

    private final PartnerRepository partnerRepository;
    private final AdminRepository adminRepository;

    @Override
    public PartnerResponseDTO getRandomAdmin(Long partnerId) {
        Partner partner = partnerRepository
                .findById(partnerId)
                .orElseThrow(() -> new DatabaseException(ErrorStatus.NO_SUCH_PARTNER));

        long total = adminRepository.countPartner(partnerId);
        if (total == 0) {
            throw new DatabaseException(ErrorStatus.NO_SUCH_ADMIN);
        }

        int limit = (int) Math.min(2, total);

        int offset = 0;
        if (total > 2) {
            offset = ThreadLocalRandom.current().nextInt(0, (int) (total - limit + 1));
        }

        Pageable pageable = PageRequest.of(offset, limit);
        List<Admin> picked = adminRepository.findPartnerWithOffset(partner.getId(), pageable);
        List<PartnerResponseDTO.AdminLiteDTO> admins =
                picked.stream().map(PartnerResponseDTO.AdminLiteDTO::from).collect(Collectors.toList());

        return new PartnerResponseDTO(admins);
    }
}
