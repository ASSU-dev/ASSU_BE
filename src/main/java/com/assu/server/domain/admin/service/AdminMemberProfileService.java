package com.assu.server.domain.admin.service;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.AdminProfileDTO;
import com.assu.server.domain.auth.exception.CustomAuthException;
import com.assu.server.domain.auth.service.profile.AdminProfileWriter;
import com.assu.server.domain.auth.service.profile.MemberPhoneReader;
import com.assu.server.domain.auth.service.profile.MemberProfileReader;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminMemberProfileService implements MemberProfileReader, MemberPhoneReader, AdminProfileWriter {

    private final AdminRepository adminRepository;

    @Override
    public UserRole role() {
        return UserRole.ADMIN;
    }

    @Override
    public Optional<UserBasicInfoDTO> readBasicInfo(Long memberId) {
        return adminRepository.findById(memberId).map(AdminMemberProfileService::toBasicInfo);
    }

    @Override
    public boolean isPhoneInUseByActiveMember(String phoneNum) {
        return adminRepository.existsByPhoneNumAndMember_DeletedAtIsNull(phoneNum);
    }

    @Override
    public Optional<String> findPhoneNum(Long memberId) {
        return adminRepository.findById(memberId).map(Admin::getPhoneNum);
    }

    @Override
    public String getRegisteredPhoneNum(Long memberId) {
        return adminRepository
                .findById(memberId)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER))
                .getPhoneNum();
    }

    @Override
    @Transactional
    public UserBasicInfoDTO register(Member member, AdminProfileDTO profile) {
        Admin admin = adminRepository.save(Admin.builder()
                .major(profile.major())
                .department(profile.department())
                .university(profile.university())
                .member(member)
                .name(profile.name())
                .phoneNum(profile.phoneNum())
                .isPhoneVerified(true)
                .officeAddress(profile.officeAddress())
                .detailAddress(profile.detailAddress())
                .signImageUrl(profile.signImageUrl())
                .point(profile.point())
                .latitude(profile.latitude())
                .longitude(profile.longitude())
                .build());
        return toBasicInfo(admin);
    }

    @Override
    @Transactional
    public UserBasicInfoDTO restore(Long adminId, AdminProfileDTO profile) {
        Admin admin = adminRepository
                .findById(adminId)
                .orElseThrow(() -> new CustomAuthException(ErrorStatus.NO_SUCH_MEMBER));
        admin.updateOrganizationInfo(
                profile.name(),
                profile.phoneNum(),
                profile.officeAddress(),
                profile.detailAddress(),
                profile.signImageUrl(),
                profile.major(),
                profile.department(),
                profile.university(),
                profile.point(),
                profile.latitude(),
                profile.longitude());
        return toBasicInfo(adminRepository.save(admin));
    }

    private static UserBasicInfoDTO toBasicInfo(Admin admin) {
        return UserBasicInfoDTO.of(admin.getName(), admin.getUniversity(), admin.getDepartment(), admin.getMajor());
    }
}
