package com.assu.server.domain.auth.service.profile;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.common.enums.UserRole;
import java.util.Optional;

public interface MemberProfileReader {

    UserRole role();

    Optional<UserBasicInfoDTO> readBasicInfo(Long memberId);
}
