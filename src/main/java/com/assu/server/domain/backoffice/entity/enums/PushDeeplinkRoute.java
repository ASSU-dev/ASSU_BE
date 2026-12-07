package com.assu.server.domain.backoffice.entity.enums;

import com.assu.server.domain.notification.entity.enums.DeeplinkRoute;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PushDeeplinkRoute {
    HOME(DeeplinkRoute.HOME),
    NOTIFICATIONS(DeeplinkRoute.NOTIFICATIONS),
    CHAT_LIST(DeeplinkRoute.CHAT_LIST),
    PARTNERSHIP_SUGGESTIONS(DeeplinkRoute.PARTNERSHIP_SUGGESTIONS),
    STORE_DETAIL(DeeplinkRoute.STORE_DETAIL);

    private final DeeplinkRoute route;
}
