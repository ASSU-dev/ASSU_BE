package com.assu.server.domain.auth.dto.common;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.backoffice.entity.BackofficeUser;
import com.assu.server.domain.partner.entity.Partner;
import com.assu.server.domain.student.entity.Student;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "사용자 기본 정보")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserBasicInfoDTO(
        @Schema(description = "이름/업체명/단체명", example = "홍길동") String name,

        @Schema(description = "대학교", example = "숭실대학교") String university,

        @Schema(description = "단과대", example = "IT공과대학") String department,

        @Schema(description = "전공/학과", example = "소프트웨어학부") String major) {
    public static UserBasicInfoDTO from(Student student) {
        return new UserBasicInfoDTO(
                student.getName(),
                student.getUniversity() != null ? student.getUniversity().getDisplayName() : null,
                student.getDepartment() != null ? student.getDepartment().getDisplayName() : null,
                student.getMajor() != null ? student.getMajor().getDisplayName() : null);
    }

    public static UserBasicInfoDTO from(Admin admin) {
        return new UserBasicInfoDTO(
                admin.getName(),
                admin.getUniversity() != null ? admin.getUniversity().getDisplayName() : null,
                admin.getDepartment() != null ? admin.getDepartment().getDisplayName() : null,
                admin.getMajor() != null ? admin.getMajor().getDisplayName() : null);
    }

    public static UserBasicInfoDTO from(Partner partner) {
        return nameOnly(partner.getName());
    }

    public static UserBasicInfoDTO from(BackofficeUser backofficeUser) {
        return nameOnly(backofficeUser.getName());
    }

    public static UserBasicInfoDTO nameOnly(String name) {
        return new UserBasicInfoDTO(name, null, null, null);
    }
}
