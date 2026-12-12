package com.assu.server.domain.auth.event;

import com.assu.server.domain.common.enums.UserRole;

// member 행을 지우기 직전 같은 트랜잭션에서 동기로 발행한다. 리스너가 실패하면 하드 삭제 전체가 롤백된다
public record MemberHardDeletionEvent(Long memberId, UserRole role) {

    // 업체 소유 가게에 묶인 제휴를 찾으려면 가게 연결을 끊기 전에 정리해야 한다
    public static final int DETACH_PARTNERSHIPS = 0;
    public static final int CLEAN_UP_RELATED_DATA = 100;
    // 프로필은 다른 데이터가 FK로 참조하므로 마지막에 지운다
    public static final int DELETE_PROFILE = 200;
}
