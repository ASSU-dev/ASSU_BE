package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.service.profile.MemberProfileReader;
import com.assu.server.domain.backoffice.repository.BackofficeUserRepository;
import com.assu.server.domain.common.enums.UserRole;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BackofficeMemberProfileReader implements MemberProfileReader {

    private final BackofficeUserRepository backofficeUserRepository;

    @Override
    public UserRole role() {
        return UserRole.BACKOFFICE;
    }

    @Override
    public Optional<UserBasicInfoDTO> readBasicInfo(Long memberId) {
        return backofficeUserRepository.findById(memberId).map(user -> UserBasicInfoDTO.nameOnly(user.getName()));
    }
}
