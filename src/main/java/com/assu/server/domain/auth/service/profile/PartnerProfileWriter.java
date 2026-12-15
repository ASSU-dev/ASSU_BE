package com.assu.server.domain.auth.service.profile;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;
import com.assu.server.domain.member.entity.Member;

public interface PartnerProfileWriter {

    UserBasicInfoDTO register(Member member, PartnerProfileDTO profile);

    UserBasicInfoDTO restore(Long partnerId, PartnerProfileDTO profile);
}
