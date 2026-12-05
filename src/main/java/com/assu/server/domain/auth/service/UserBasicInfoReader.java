package com.assu.server.domain.auth.service;

import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.backoffice.repository.BackofficeUserRepository;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partner.repository.PartnerRepository;
import com.assu.server.domain.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserBasicInfoReader {

    private static final UserBasicInfoDTO EMPTY = UserBasicInfoDTO.nameOnly(null);

    private final StudentRepository studentRepository;
    private final AdminRepository adminRepository;
    private final PartnerRepository partnerRepository;
    private final BackofficeUserRepository backofficeUserRepository;

    public UserBasicInfoDTO read(Member member) {
        Long id = member.getId();
        return switch (member.getRole()) {
            case STUDENT ->
                studentRepository.findById(id).map(UserBasicInfoDTO::from).orElse(EMPTY);
            case ADMIN ->
                adminRepository.findById(id).map(UserBasicInfoDTO::from).orElse(EMPTY);
            case PARTNER ->
                partnerRepository.findById(id).map(UserBasicInfoDTO::from).orElse(EMPTY);
            case BACKOFFICE ->
                backofficeUserRepository
                        .findById(id)
                        .map(UserBasicInfoDTO::from)
                        .orElse(EMPTY);
        };
    }
}
