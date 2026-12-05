package com.assu.server.domain.partnership.service;

import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partnership.dto.AdminPartnershipCheckResponseDTO;
import com.assu.server.domain.partnership.dto.ManualPartnershipRequestDTO;
import com.assu.server.domain.partnership.dto.ManualPartnershipResponseDTO;
import com.assu.server.domain.partnership.dto.PartnerPartnershipCheckResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipDetailResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.partnership.dto.SuspendedPaperResponseDTO;
import com.assu.server.domain.partnership.dto.WritePartnershipRequestDTO;
import com.assu.server.domain.partnership.dto.WritePartnershipResponseDTO;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

public interface PartnershipService {

    WritePartnershipResponseDTO updatePartnership(WritePartnershipRequestDTO request, Long memberId, UserRole role);

    PartnershipUsageResponseDTO recordPartnershipUsage(PartnershipFinalRequestDTO dto, Member member);

    Page<WritePartnershipResponseDTO> listPartnershipsForAdmin(Pageable pageable, Long adminId);

    Page<WritePartnershipResponseDTO> listPartnershipsForPartner(Pageable pageable, Long partnerId);

    PartnershipDetailResponseDTO getPartnership(Long partnershipId, Long memberId, UserRole role);

    List<SuspendedPaperResponseDTO> getSuspendedPapers(Long adminId);

    PartnershipStatusUpdateResponseDTO updatePartnershipStatus(
            Long partnershipId, PartnershipStatusUpdateRequestDTO request, Long memberId, UserRole role);

    ManualPartnershipResponseDTO createManualPartnership(
            ManualPartnershipRequestDTO request, Long adminId, MultipartFile contractImage);

    PartnershipDraftResponseDTO createDraftPartnership(PartnershipDraftRequestDTO request, Long adminId);

    void deletePartnership(Long paperId, Long memberId, UserRole role);

    void deleteSuspendedPaper(Long paperId, Long adminId);

    AdminPartnershipCheckResponseDTO checkPartnershipWithPartner(Long adminId, Long partnerId);

    PartnerPartnershipCheckResponseDTO checkPartnershipWithAdmin(Long partnerId, Long adminId);
}
