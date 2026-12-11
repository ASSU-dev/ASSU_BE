package com.assu.server.domain.auth.service.profile;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.AdminProfileDTO;
import com.assu.server.domain.member.entity.Member;

public interface AdminProfileWriter {

    UserBasicInfoDTO register(Member member, AdminProfileDTO profile);

    UserBasicInfoDTO restore(Long adminId, AdminProfileDTO profile);
}
