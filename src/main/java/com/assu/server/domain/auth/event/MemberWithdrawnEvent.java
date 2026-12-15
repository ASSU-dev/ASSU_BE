package com.assu.server.domain.auth.event;

import com.assu.server.domain.common.enums.UserRole;

public record MemberWithdrawnEvent(Long memberId, UserRole role) {}
