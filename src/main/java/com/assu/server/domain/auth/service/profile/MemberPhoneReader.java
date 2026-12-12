package com.assu.server.domain.auth.service.profile;

import com.assu.server.domain.common.enums.UserRole;
import java.util.Optional;

public interface MemberPhoneReader {

    UserRole role();

    boolean isPhoneInUseByActiveMember(String phoneNum);

    Optional<String> findPhoneNum(Long memberId);

    // 복구 본인 확인용: 프로필이 없으면 NO_SUCH_MEMBER, 프로필은 있는데 번호가 없으면 null
    String getRegisteredPhoneNum(Long memberId);
}
