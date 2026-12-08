package com.assu.server.domain.chat.service;

import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.common.enums.UserRole;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partner.repository.PartnerRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 채팅 참여자는 학생회(ADMIN)와 제휴업체(PARTNER)뿐이라 두 프로필에서만 이름을 찾는다
@Component
@RequiredArgsConstructor
public class ChatMemberNameResolver {

    private final AdminRepository adminRepository;
    private final PartnerRepository partnerRepository;

    public String resolve(Member member) {
        return resolveAll(List.of(member)).get(member.getId());
    }

    public Map<Long, String> resolveAll(Collection<Member> members) {
        List<Long> adminIds = idsOf(members, UserRole.ADMIN);
        List<Long> partnerIds = idsOf(members, UserRole.PARTNER);

        Map<Long, String> names = new HashMap<>();
        if (!adminIds.isEmpty()) {
            adminRepository.findAllById(adminIds).forEach(admin -> names.put(admin.getId(), admin.getName()));
        }
        if (!partnerIds.isEmpty()) {
            partnerRepository.findAllById(partnerIds).forEach(partner -> names.put(partner.getId(), partner.getName()));
        }
        return names;
    }

    private List<Long> idsOf(Collection<Member> members, UserRole role) {
        return members.stream()
                .filter(member -> member.getRole() == role)
                .map(Member::getId)
                .distinct()
                .toList();
    }
}
