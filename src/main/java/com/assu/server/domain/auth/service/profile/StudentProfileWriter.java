package com.assu.server.domain.auth.service.profile;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.StudentProfileDTO;
import com.assu.server.domain.member.entity.Member;

public interface StudentProfileWriter {

    UserBasicInfoDTO register(Member member, StudentProfileDTO profile);

    UserBasicInfoDTO restore(Long studentId, StudentProfileDTO profile);

    UserBasicInfoDTO refresh(Long studentId, StudentProfileDTO profile);
}
