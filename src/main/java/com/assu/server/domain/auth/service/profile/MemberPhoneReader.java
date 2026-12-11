package com.assu.server.domain.auth.service.profile;

import com.assu.server.domain.common.enums.UserRole;
import java.util.Optional;

public interface MemberPhoneReader {

    UserRole role();

    boolean isPhoneInUseByActiveMember(String phoneNum);

    Optional<String> findPhoneNum(Long memberId);
}
