package com.assu.server.domain.partner.service;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.service.profile.MemberPhoneReader;
import com.assu.server.domain.auth.service.profile.MemberProfileReader;
import com.assu.server.domain.auth.service.profile.PartnerProfileWriter;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PartnerMemberProfileService implements MemberProfileReader, MemberPhoneReader, PartnerProfileWriter {

    private final PartnerRepository partnerRepository;

    @Override
    public UserRole role() {
        return UserRole.PARTNER;
    }

    @Override
    public Optional<UserBasicInfoDTO> readBasicInfo(Long memberId) {
        return partnerRepository.findById(memberId).map(partner -> UserBasicInfoDTO.nameOnly(partner.getName()));
    }

    @Override
    public boolean isPhoneInUseByActiveMember(String phoneNum) {
        return partnerRepository.existsByPhoneNumAndMember_DeletedAtIsNull(phoneNum);
    }

    @Override
    public Optional<String> findPhoneNum(Long memberId) {
        return partnerRepository.findById(memberId).map(Partner::getPhoneNum);
    }

    @Override
    public String getRegisteredPhoneNum(Long memberId) {
        return partnerRepository
                .findById(memberId)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER))
                .getPhoneNum();
    }

    @Override
    @Transactional
    public UserBasicInfoDTO register(Member member, PartnerProfileDTO profile) {
        Partner partner = partnerRepository.save(Partner.builder()
                .member(member)
                .name(profile.name())
                .phoneNum(profile.phoneNum())
                .isPhoneVerified(profile.isPhoneVerified())
                .address(profile.address())
                .detailAddress(profile.detailAddress())
                .licenseUrl(profile.licenseUrl())
                .point(profile.point())
                .latitude(profile.latitude())
                .longitude(profile.longitude())
                .build());
        return UserBasicInfoDTO.nameOnly(partner.getName());
    }

    @Override
    @Transactional
    public UserBasicInfoDTO restore(Long partnerId, PartnerProfileDTO profile) {
        Partner partner = partnerRepository
                .findById(partnerId)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        partner.updateBusinessInfo(
                profile.name(),
                profile.phoneNum(),
                profile.address(),
                profile.detailAddress(),
                profile.licenseUrl(),
                profile.point(),
                profile.latitude(),
                profile.longitude());
        partnerRepository.save(partner);
        return UserBasicInfoDTO.nameOnly(partner.getName());
    }
}
