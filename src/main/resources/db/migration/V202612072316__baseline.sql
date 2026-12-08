-- prod(assu_db, MariaDB 11.4.10) schema snapshot at 2026-12-07 23:16 KST

create sequence admin_user_seq start with 1 minvalue 1 maxvalue 9223372036854775806 increment by 50 nocache nocycle engine=InnoDB;

create table backoffice_audit_log
(
    id                   bigint auto_increment
        primary key,
    created_at           datetime(6)                 null,
    updated_at           datetime(6)                 null,
    action               varchar(64)                 null,
    backoffice_member_id bigint                      null,
    client_ip            varchar(64)                 null,
    duration_ms          bigint                      null,
    error_message        varchar(500)                null,
    handler              varchar(255)                not null,
    http_method          varchar(16)                 not null,
    http_status_code     int                         null,
    request_uri          varchar(512)                not null,
    status               enum ('FAILURE', 'SUCCESS') not null,
    target_resource_id   varchar(128)                null
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table backoffice_push_log
(
    id                bigint auto_increment
        primary key,
    body              text                                                      not null,
    deep_link         varchar(255)                                              null,
    receiver_id       bigint                                                    null,
    recipient_count   int                                                       not null,
    sent_at           datetime(6)                                               not null,
    sent_by_member_id bigint                                                    not null,
    target_type       enum ('ADMIN', 'ALL', 'INDIVIDUAL', 'PARTNER', 'STUDENT') not null,
    title             varchar(255)                                              not null
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table member
(
    id                       bigint auto_increment
        primary key,
    created_at               datetime(6)                                     null,
    updated_at               datetime(6)                                     null,
    deleted_at               datetime(6)                                     null,
    is_activated             enum ('ACTIVE', 'BLANK', 'INACTIVE', 'SUSPEND') not null,
    profile_url              varchar(255)                                    null,
    role                     varchar(255)                                    not null,
    phone_verified_at        datetime(6)                                     null,
    is_location_term_agreed  bit                                             not null,
    is_marketing_term_agreed bit                                             not null,
    chat_blocked             tinyint(1) default 0                            not null
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table paper_content_bak_20261201
(
    id             bigint default 0             not null,
    created_at     datetime(6)                  null,
    updated_at     datetime(6)                  null,
    category       varchar(255)                 null,
    cost           bigint                       null,
    criterion_type enum ('HEADCOUNT', 'PRICE')  null,
    discount       bigint                       null,
    option_type    enum ('DISCOUNT', 'SERVICE') null,
    people         int                          null,
    paper_id       bigint                       null,
    note           text                         null,
    another_type   bit                          null
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table qr
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6)                null,
    updated_at datetime(6)                null,
    admin_name varchar(255)               null,
    sort       enum ('REVIEW', 'SUGGEST') null,
    user_id    bigint                     null
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table shedlock
(
    name       varchar(64)  not null
        primary key,
    lock_until datetime(3)  not null,
    locked_at  datetime(3)  not null,
    locked_by  varchar(255) not null
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table term
(
    id             bigint auto_increment
        primary key,
    created_at     datetime(6)  null,
    updated_at     datetime(6)  null,
    agreed_date    date         null,
    content        varchar(255) null,
    disagreed_date date         null,
    is_agreed      bit          null,
    title          varchar(255) null
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table admin
(
    id                bigint not null
        primary key,
    department        enum ('AI', 'BUSINESS', 'ECONOMICS', 'ENGINEERING', 'HUMANITIES', 'IT', 'LAW', 'LIBERAL_STUDIES', 'NATURAL_SCIENCE', 'SOCIAL_SCIENCE') null,
    detail_address    varchar(255) null,
    is_sign_verified  bit null,
    latitude          double not null,
    longitude         double not null,
    major             enum ('ACCOUNTING', 'ACCOUNTING_TAX', 'AI_CONVERGENCE', 'AI_SOFTWARE', 'ARCHITECTURE', 'BIOMEDICAL_SYSTEMS', 'BUSINESS_ADMINISTRATION', 'CHEMICAL_ENGINEERING', 'CHEMISTRY', 'CHINESE_LITERATURE', 'CHRISTIAN_STUDIES', 'COMPUTER_SCIENCE', 'CREATIVE_ARTS', 'DIGITAL_MEDIA', 'ECONOMICS', 'ELECTRICAL_ENGINEERING', 'ELECTRONIC_ENGINEERING', 'ENGLISH_LITERATURE', 'FINANCE', 'FINANCIAL_ECONOMICS', 'FRENCH_LITERATURE', 'GERMAN_LITERATURE', 'GLOBAL_MEDIA', 'GLOBAL_TRADE', 'HISTORY', 'INDUSTRIAL_INFO_SYSTEMS', 'INFORMATION_SECURITY', 'INFORMATION_SOCIETY', 'INNOVATION_MANAGEMENT', 'INTERNATIONAL_LAW', 'INTERNATIONAL_TRADE', 'JAPANESE_LITERATURE', 'KOREAN_LITERATURE', 'LAW', 'LIBERAL_STUDIES', 'LIFELONG_EDUCATION', 'MATERIALS_SCIENCE', 'MATHEMATICS', 'MECHANICAL_ENGINEERING', 'MEDIA_COMMUNICATION', 'PHILOSOPHY', 'PHYSICS', 'POLITICAL_SCIENCE', 'PUBLIC_ADMINISTRATION', 'SOFTWARE', 'SOCIAL_WELFARE', 'SPORTS', 'STATISTICS_ACTUARIAL', 'VENTURE_MANAGEMENT', 'VENTURE_SME', 'WELFARE_MANAGEMENT') null,
    name              varchar(255) null,
    office_address    varchar(255) null,
    point             geometry null,
    sign_url          varchar(255) null,
    sign_verified_at  datetime(6) null,
    university        enum ('SSU') not null,
    detail            varchar(255) null,
    sign_image_url    varchar(255) null,
    is_phone_verified tinyint(1) default 1 not null,
    phone_num         varchar(255) null,
    constraint FKb38f16rgub173el1whkjdf0u2
        foreign key (id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table app_review
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6) null,
    updated_at datetime(6) null,
    content    text        not null,
    rate       int         not null,
    member_id  bigint      not null,
    constraint FK9tmbe6yvxqetkmvk09jk21qi7
        foreign key (member_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table backoffice_user
(
    id   bigint       not null
        primary key,
    name varchar(255) not null,
    constraint FK1xap4li6pbqdt9k65oh5q6wxd
        foreign key (id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table block
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6) null,
    updated_at datetime(6) null,
    blocked_id bigint      not null,
    blocker_id bigint      not null,
    constraint FKo3q4wv2uen3degjx9q27gxydt
        foreign key (blocker_id) references member (id),
    constraint FKs7y2qykjfj3ytfoewwjwjaq7t
        foreign key (blocked_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table common_auth
(
    member_id         bigint       not null
        primary key,
    created_at        datetime(6)  null,
    updated_at        datetime(6)  null,
    email             varchar(255) not null,
    last_login_at     datetime(6)  null,
    password          varchar(255) not null,
    is_email_verified tinyint(1)   null,
    constraint ux_common_auth_email
        unique (email),
    constraint FKro5ps50nntdr7jmy97tkx6bvv
        foreign key (member_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table device_token
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6)  null,
    updated_at datetime(6)  null,
    active     bit          not null,
    token      varchar(200) not null,
    member_id  bigint       not null,
    constraint uk_token_member
        unique (token, member_id),
    constraint FKqbpc6xf21ge7sek3op9t4ru3v
        foreign key (member_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table inquiry
(
    id          bigint auto_increment
        primary key,
    created_at  datetime(6)                  null,
    updated_at  datetime(6)                  null,
    answer      text                         null,
    answered_at datetime(6)                  null,
    content     text                         not null,
    email       varchar(120)                 not null,
    status      enum ('ANSWERED', 'WAITING') not null,
    title       varchar(120)                 not null,
    member_id   bigint                       not null,
    constraint FKf47xlnlpohnc6gd4k511g0wra
        foreign key (member_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table notification
(
    id              bigint auto_increment
        primary key,
    created_at      datetime(6)                                                                                                         null,
    updated_at      datetime(6)                                                                                                         null,
    deeplink        varchar(255)                                                                                                        null,
    is_read         bit                                                                                                                 not null,
    message_preview text                                                                                                                not null,
    read_at         datetime(6)                                                                                                         null,
    ref_id          bigint                                                                                                              null,
    title           varchar(255)                                                                                                        not null,
    type            enum ('ADMIN_ALL', 'BACKOFFICE', 'CHAT', 'ORDER', 'PARTNER_ALL', 'PARTNER_PROPOSAL', 'PARTNER_SUGGESTION', 'STAMP') not null,
    receiver_id     bigint                                                                                                              not null,
    constraint FK1jpw68rbaxvu8u5l1dniain1l
        foreign key (receiver_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table notification_setting
(
    id        bigint auto_increment
        primary key,
    enabled   bit                                                                                                                 not null,
    type      enum ('ADMIN_ALL', 'BACKOFFICE', 'CHAT', 'ORDER', 'PARTNER_ALL', 'PARTNER_PROPOSAL', 'PARTNER_SUGGESTION', 'STAMP') not null,
    member_id bigint                                                                                                              not null,
    constraint UKqaa26yeefcn8a7gv1p0elg1aj
        unique (member_id, type),
    constraint FKlfw5h9l15kryakerd2pw23mkp
        foreign key (member_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table partner
(
    id                  bigint               not null
        primary key,
    address             varchar(255)         null,
    detail_address      varchar(255)         null,
    is_license_verified bit                  null,
    latitude            double               not null,
    license_url         varchar(255)         null,
    license_verified_at datetime(6)          null,
    longitude           double               not null,
    name                varchar(255)         null,
    point               geometry             null,
    is_phone_verified   tinyint(1) default 1 not null,
    phone_num           varchar(255)         null,
    constraint FKs1cplsha5uv79f35vgl26r8kj
        foreign key (id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table report
(
    id          bigint auto_increment
        primary key,
    created_at  datetime(6)                                                                                                                                                                                                                                                                                                                                 null,
    updated_at  datetime(6)                                                                                                                                                                                                                                                                                                                                 null,
    report_type enum ('REVIEW_FALSE_INFORMATION', 'REVIEW_INAPPROPRIATE_CONTENT', 'REVIEW_SPAM', 'STUDENT_USER_FRAUD', 'STUDENT_USER_HARASSMENT', 'STUDENT_USER_INAPPROPRIATE_CONTENT', 'STUDENT_USER_OTHER', 'STUDENT_USER_PRIVACY_VIOLATION', 'STUDENT_USER_SPAM', 'SUGGESTION_FALSE_INFORMATION', 'SUGGESTION_INAPPROPRIATE_CONTENT', 'SUGGESTION_SPAM') not null,
    status      enum ('PENDING', 'PROCESSED', 'REJECTED', 'UNDER_REVIEW')                                                                                                                                                                                                                                                                                   null,
    target_id   bigint                                                                                                                                                                                                                                                                                                                                      not null,
    target_type enum ('REVIEW', 'STUDENT_USER', 'SUGGESTION')                                                                                                                                                                                                                                                                                               not null,
    reported_id bigint                                                                                                                                                                                                                                                                                                                                      null,
    reporter_id bigint                                                                                                                                                                                                                                                                                                                                      not null,
    constraint uk_report_reporter_target
        unique (reporter_id, target_type, target_id),
    constraint FK1uivt2jamt7slp3banldgnsef
        foreign key (reporter_id) references member (id),
    constraint FK6ovdlwgf174uw16m9cynvbgal
        foreign key (reported_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table ssu_auth
(
    member_id        bigint      not null
        primary key,
    created_at       datetime(6) null,
    updated_at       datetime(6) null,
    authenticated_at datetime(6) null,
    is_authenticated bit         not null,
    student_number   varchar(20) not null,
    constraint ux_ssu_auth_student_id
        unique (student_number),
    constraint FKoo0v71uquhgemgw4hcredeaa
        foreign key (member_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table student
(
    id                bigint not null
        primary key,
    department        enum ('AI', 'BUSINESS', 'ECONOMICS', 'ENGINEERING', 'HUMANITIES', 'IT', 'LAW', 'LIBERAL_STUDIES', 'NATURAL_SCIENCE', 'SOCIAL_SCIENCE') null,
    enrollment_status enum ('ENROLLED', 'GRADUATED', 'LEAVE') null,
    major             enum ('ACCOUNTING', 'ACCOUNTING_TAX', 'AI_CONVERGENCE', 'AI_SOFTWARE', 'ARCHITECTURE', 'BIOMEDICAL_SYSTEMS', 'BUSINESS_ADMINISTRATION', 'CHEMICAL_ENGINEERING', 'CHEMISTRY', 'CHINESE_LITERATURE', 'CHRISTIAN_STUDIES', 'COMPUTER_SCIENCE', 'CREATIVE_ARTS', 'DIGITAL_MEDIA', 'ECONOMICS', 'ELECTRICAL_ENGINEERING', 'ELECTRONIC_ENGINEERING', 'ENGLISH_LITERATURE', 'FINANCE', 'FINANCIAL_ECONOMICS', 'FRENCH_LITERATURE', 'GERMAN_LITERATURE', 'GLOBAL_MEDIA', 'GLOBAL_TRADE', 'HISTORY', 'INDUSTRIAL_INFO_SYSTEMS', 'INFORMATION_SECURITY', 'INFORMATION_SOCIETY', 'INNOVATION_MANAGEMENT', 'INTERNATIONAL_LAW', 'INTERNATIONAL_TRADE', 'JAPANESE_LITERATURE', 'KOREAN_LITERATURE', 'LAW', 'LIBERAL_STUDIES', 'LIFELONG_EDUCATION', 'MATERIALS_SCIENCE', 'MATHEMATICS', 'MECHANICAL_ENGINEERING', 'MEDIA_COMMUNICATION', 'PHILOSOPHY', 'PHYSICS', 'POLITICAL_SCIENCE', 'PUBLIC_ADMINISTRATION', 'SOFTWARE', 'SOCIAL_WELFARE', 'SPORTS', 'STATISTICS_ACTUARIAL', 'VENTURE_MANAGEMENT', 'VENTURE_SME', 'WELFARE_MANAGEMENT') null,
    name              varchar(255) null,
    stamp             int not null,
    status            enum ('DELETED', 'NORMAL', 'REPORTED') null,
    university        enum ('SSU') null,
    year_semester     varchar(255) null,
    last_stamped_at   datetime(6) null,
    constraint FK943wl3x5u682w4gp5lx05lmgn
        foreign key (id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table term_agreement
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6) null,
    updated_at datetime(6) null,
    member_id  bigint      null,
    term_id    bigint      null,
    constraint FK2l0avv66evshfgeqr6f4bqw6h
        foreign key (member_id) references member (id),
    constraint FKhksnjpep6cp1k4pscd01nv2e5
        foreign key (term_id) references term (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table admin_user
(
    id         bigint      not null
        primary key,
    created_at datetime(6) null,
    updated_at datetime(6) null,
    admin_id   bigint      null,
    student_id bigint      null,
    constraint FK6riv77k0nalyptrxhp08k4aw8
        foreign key (admin_id) references admin (id),
    constraint FKcb92o77umegyp8d4gd5eukuk8
        foreign key (student_id) references student (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table chatting_room
(
    id                bigint auto_increment
        primary key,
    created_at        datetime(6)                                     null,
    updated_at        datetime(6)                                     null,
    admin_view_name   varchar(255)                                    null,
    member_count      int                                             not null,
    name              varchar(255)                                    null,
    partner_view_name varchar(255)                                    null,
    status            enum ('ACTIVE', 'BLANK', 'INACTIVE', 'SUSPEND') null,
    admin_id          bigint                                          null,
    partner_id        bigint                                          null,
    constraint uk_chatting_room_admin_partner
        unique (admin_id, partner_id),
    constraint FKhsb93wtm1cuu6hfky1sw6wemp
        foreign key (admin_id) references admin (id),
    constraint FKl7wh1cuhkpblmukny0m1d6cnb
        foreign key (partner_id) references partner (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table notification_outbox
(
    id              bigint auto_increment
        primary key,
    retry_count     int                                                         not null,
    status          enum ('DISPATCHED', 'FAILED', 'PENDING', 'SENDING', 'SENT') not null,
    notification_id bigint                                                      not null,
    next_attempt_at datetime(6)                                                 null,
    constraint UKrxv4x9y12lh84ky8x2b27ostb
        unique (notification_id),
    constraint FK8xdyw1u8iwwn0s1t6la82b5or
        foreign key (notification_id) references notification (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table partnership_usage
(
    id                  bigint auto_increment
        primary key,
    created_at          datetime(6)  null,
    updated_at          datetime(6)  null,
    admin_name          varchar(255) null,
    content_id          bigint       null,
    date                date         null,
    discount            int          null,
    is_reviewed         bit          null,
    paper_id            bigint       null,
    partnership_content varchar(255) null,
    place               varchar(255) null,
    student_id          bigint       null,
    constraint FKivypfv5pfnxg0m7eflfkmgrx6
        foreign key (student_id) references student (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table stamp_event_applicant
(
    id            bigint auto_increment
        primary key,
    created_at    datetime(6)  null,
    updated_at    datetime(6)  null,
    applied_at    datetime(6)  null,
    event_version varchar(255) null,
    student_id    bigint       null,
    constraint FK9qi7ovv5u26x2r2hnl5pyxu8x
        foreign key (student_id) references student (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table store
(
    id             bigint auto_increment
        primary key,
    created_at     datetime(6)                                     null,
    updated_at     datetime(6)                                     null,
    address        varchar(255)                                    null,
    detail_address varchar(255)                                    null,
    is_activate    enum ('ACTIVE', 'BLANK', 'INACTIVE', 'SUSPEND') null,
    latitude       double                                          not null,
    longitude      double                                          not null,
    name           varchar(255)                                    null,
    point          geometry                                        null,
    rate           int                                             null,
    partner_id     bigint                                          null,
    store_category varchar(50)                                     null,
    link_type      enum ('EXTERNAL')                               null,
    constraint UK793vsyydq2mhl586kg0wbp28w
        unique (partner_id),
    constraint FKafgfyj6lnojqpsek51vswcpum
        foreign key (partner_id) references partner (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table student_admin_mapping
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6) null,
    updated_at datetime(6) null,
    admin_id   bigint      not null,
    student_id bigint      not null,
    constraint FK1vsyaaj1qq5aha70d9726sws5
        foreign key (student_id) references student (id),
    constraint FK50cxtvlcndviaee5bc0rfjysl
        foreign key (admin_id) references admin (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table suggestion
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6)                            null,
    updated_at datetime(6)                            null,
    content    varchar(255)                           null,
    status     enum ('DELETED', 'NORMAL', 'REPORTED') null,
    store_name varchar(255)                           null,
    admin_id   bigint                                 null,
    student_id bigint                                 null,
    checked_at datetime(6)                            null,
    constraint FK4eg7s7y5ppv2c70fc0wijolxp
        foreign key (student_id) references student (id),
    constraint FKlnjp06n57xn7eg0o22ambcntu
        foreign key (admin_id) references admin (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table associate_certification
(
    id            bigint auto_increment
        primary key,
    created_at    datetime(6)                             null,
    updated_at    datetime(6)                             null,
    is_certified  bit                                     null,
    people_number int                                     null,
    status        enum ('COMPLETED', 'EXPIRED', 'OPENED') null,
    table_number  int                                     null,
    partner_id    bigint                                  null,
    store_id      bigint                                  null,
    student_id    bigint                                  null,
    session_id    bigint                                  null,
    used_at       datetime(6)                             null,
    constraint FKnhc75pdmpmfpas4tfv1krwn7k
        foreign key (student_id) references student (id),
    constraint FKoc1ufjproep41ifkyt05ts2it
        foreign key (partner_id) references partner (id),
    constraint FKtp3n8fs0so23hhctxvl0002pb
        foreign key (store_id) references store (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table home_curation
(
    id                        bigint auto_increment
        primary key,
    created_at                datetime(6)  null,
    updated_at                datetime(6)  null,
    featured_discount_content varchar(255) null,
    title                     varchar(255) not null,
    featured_store_id         bigint       null,
    constraint FK2vvr49osahloji1wcqdmrmfa8
        foreign key (featured_store_id) references store (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table message
(
    id           bigint auto_increment
        primary key,
    created_at   datetime(6)                                  null,
    updated_at   datetime(6)                                  null,
    deleted      bit                                          null,
    is_read      bit                                          not null,
    message      varchar(255)                                 null,
    type         enum ('TEXT', 'PROPOSAL', 'SYSTEM', 'GUIDE') null,
    unread_count int                                          null,
    room_id      bigint                                       null,
    receiver_id  bigint                                       null,
    sender_id    bigint                                       not null,
    constraint FK1ax50611msqcp3svsqhvo76wr
        foreign key (room_id) references chatting_room (id),
    constraint FK3278rrjnqnqc6vwm8l4v2xydc
        foreign key (receiver_id) references member (id),
    constraint FKt23a3aa8rhuah50164n3syecy
        foreign key (sender_id) references member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table paper
(
    id                               bigint auto_increment
        primary key,
    created_at                       datetime(6)                                     null,
    updated_at                       datetime(6)                                     null,
    contract_image_key               varchar(512)                                    null,
    is_activated                     enum ('ACTIVE', 'BLANK', 'INACTIVE', 'SUSPEND') null,
    partnership_period_end           date                                            null,
    partnership_period_start         date                                            null,
    admin_id                         bigint                                          null,
    partner_id                       bigint                                          null,
    store_id                         bigint                                          null,
    status_before_partner_withdrawal enum ('ACTIVE', 'BLANK', 'INACTIVE', 'SUSPEND') null,
    constraint FKei0gkfknwd021rnqhkqwc0qkt
        foreign key (admin_id) references admin (id),
    constraint FKotxtynv0xw61fkdhrn6cp4su9
        foreign key (partner_id) references partner (id),
    constraint FKq2f772xunoy0audt2g150yqes
        foreign key (store_id) references store (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table review
(
    id          bigint auto_increment
        primary key,
    created_at  datetime(6)                            null,
    updated_at  datetime(6)                            null,
    affiliation varchar(255)                           null,
    content     varchar(255)                           null,
    rate        int                                    null,
    status      enum ('DELETED', 'NORMAL', 'REPORTED') null,
    partner_id  bigint                                 null,
    store_id    bigint                                 null,
    student_id  bigint                                 null,
    constraint FK74d12ba8sxxu9vpnc59b43y30
        foreign key (store_id) references store (id),
    constraint FKaple62pi4jtfvyepa4150jbrf
        foreign key (student_id) references student (id),
    constraint FKclemfcdrcih4vtnjb4j40itq
        foreign key (partner_id) references partner (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table home_curation_item
(
    id                      bigint auto_increment
        primary key,
    created_at              datetime(6)  null,
    updated_at              datetime(6)  null,
    custom_discount_content varchar(255) null,
    group_index             int          not null,
    group_title             varchar(255) null,
    sort_order              int          not null,
    home_curation_id        bigint       not null,
    store_id                bigint       not null,
    constraint FK2fkm2q5yjwh0v3ggxfpbnxr85
        foreign key (home_curation_id) references home_curation (id),
    constraint FKm8dl19lgoffhqr2bxl2prfvr9
        foreign key (store_id) references store (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table paper_content
(
    id                bigint auto_increment
        primary key,
    created_at        datetime(6)                  null,
    updated_at        datetime(6)                  null,
    category          varchar(255)                 null,
    cost              bigint                       null,
    criterion_type    enum ('HEADCOUNT', 'PRICE')  null,
    discount          bigint                       null,
    option_type       enum ('DISCOUNT', 'SERVICE') null,
    people            int                          null,
    paper_id          bigint                       null,
    note              text                         null,
    another_type      bit                          null,
    benefit_condition varchar(255)                 null,
    benefit           text                         null,
    caution           varchar(255)                 null,
    min_people        int                          null,
    split_source_id   bigint                       null,
    note_before_614   text                         null,
    constraint FKpoap3y5o0ikmqkwyrt4bevjet
        foreign key (paper_id) references paper (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table qrcertification
(
    id               bigint auto_increment
        primary key,
    created_at       datetime(6) null,
    updated_at       datetime(6) null,
    is_verified      bit         null,
    verified_time    datetime(6) null,
    certification_id bigint      null,
    member_id        bigint      null,
    constraint FK20lxi5nn5i1gplyitt6adyng8
        foreign key (certification_id) references associate_certification (id),
    constraint FKpg62bitp2do2lohht0pgb5hb6
        foreign key (member_id) references student (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table review_photo
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6)   null,
    updated_at datetime(6)   null,
    key_name   varchar(255)  null,
    photo_url  varchar(2000) null,
    review_id  bigint        null,
    constraint FK80ti8nek4uv8vn4vjhpre6mwg
        foreign key (review_id) references review (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table goods
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6)  null,
    updated_at datetime(6)  null,
    belonging  varchar(255) null,
    content_id bigint       null,
    constraint FKqoq5m3cnmqi9wjcomvjwckiyp
        foreign key (content_id) references paper_content (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create table user_paper
(
    id         bigint auto_increment
        primary key,
    created_at datetime(6) null,
    updated_at datetime(6) null,
    paper_id   bigint      null,
    content_id bigint      null,
    student_id bigint      null,
    constraint uk_user_paper_student_content
        unique (student_id, content_id),
    constraint FK2v63tj6wb6vj1ff9a0p9dsagq
        foreign key (paper_id) references paper (id),
    constraint FK5x51ahf6896rdm2e5cwfsrcmx
        foreign key (content_id) references paper_content (id),
    constraint FKnfogjtv7xmqk01n8d1sqi8pq6
        foreign key (student_id) references student (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

create index idx_admin_phone_num
    on admin (phone_num);

create index idx_member_deleted_at
    on member (deleted_at);

create index idx_outbox_status_next_attempt
    on notification_outbox (status, next_attempt_at);

create index idx_message_room_receiver_read
    on message (room_id, receiver_id, is_read);

create index idx_partner_phone_num
    on partner (phone_num);

create index idx_report_target
    on report (target_type, target_id);

create index idx_paper_activated_period_end
    on paper (is_activated, partnership_period_end);

create index idx_associate_certification_session_id
    on associate_certification (session_id);

create index idx_partnership_usage_created_at
    on partnership_usage (created_at);

create index idx_partnership_usage_paper_id
    on partnership_usage (paper_id);
