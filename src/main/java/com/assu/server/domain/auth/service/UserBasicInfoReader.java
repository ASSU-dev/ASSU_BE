package com.assu.server.domain.auth.service;

import com.assu.server.domain.auth.dto.common.UserBasicInfoDTO;
import com.assu.server.domain.auth.service.profile.MemberProfileReader;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class UserBasicInfoReader {

    private static final UserBasicInfoDTO EMPTY = UserBasicInfoDTO.nameOnly(null);

    private final Map<UserRole, MemberProfileReader> readers;

    public UserBasicInfoReader(List<MemberProfileReader> readers) {
        this.readers = readers.stream().collect(Collectors.toMap(MemberProfileReader::role, Function.identity()));
    }

    public UserBasicInfoDTO read(Member member) {
        MemberProfileReader reader = readers.get(member.getRole());
        if (reader == null) {
            return EMPTY;
        }
        return reader.readBasicInfo(member.getId()).orElse(EMPTY);
    }
}
