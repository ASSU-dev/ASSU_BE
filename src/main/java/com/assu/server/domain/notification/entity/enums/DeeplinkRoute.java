package com.assu.server.domain.notification.entity.enums;

import com.assu.server.global.apiPayload.code.status.ErrorStatus;
import com.assu.server.global.exception.GeneralException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DeeplinkRoute {
    HOME("/home", false),
    NOTIFICATIONS("/notifications", false),
    CHAT_LIST("/chat", false),
    CHAT_ROOM("/chat", true),
    PARTNERSHIP_SUGGESTIONS("/partnership/suggestions", false),
    STORE_DETAIL("/stores", true);

    private final String basePath;
    private final boolean requiresTargetId;

    public String toPath(Long targetId) {
        if (requiresTargetId && targetId == null) {
            throw new GeneralException(ErrorStatus.DEEPLINK_TARGET_ID_REQUIRED);
        }
        if (!requiresTargetId && targetId != null) {
            throw new GeneralException(ErrorStatus.DEEPLINK_TARGET_ID_NOT_ALLOWED);
        }
        return requiresTargetId ? basePath + "/" + targetId : basePath;
    }
}
