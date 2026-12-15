package com.assu.server.domain.backoffice.repository;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.auth.entity.CommonAuth;
import com.assu.server.domain.auth.entity.SSUAuth;
import com.assu.server.domain.backoffice.entity.BackofficeUser;
import com.assu.server.domain.member.entity.Member;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.student.entity.Student;

public record MemberProfileRow(
        Member member,
        Student student,
        Admin admin,
        Partner partner,
        BackofficeUser backofficeUser,
        SSUAuth ssuAuth,
        CommonAuth commonAuth,
        Long storeId) {

    public String resolveName() {
        return switch (member.getRole()) {
            case STUDENT -> student != null ? student.getName() : null;
            case ADMIN -> admin != null ? admin.getName() : null;
            case PARTNER -> partner != null ? partner.getName() : null;
            case BACKOFFICE -> backofficeUser != null ? backofficeUser.getName() : null;
        };
    }

    public String email() {
        return commonAuth != null ? commonAuth.getEmail() : null;
    }

    public String studentNumber() {
        return ssuAuth != null ? ssuAuth.getStudentNumber() : null;
    }
}
