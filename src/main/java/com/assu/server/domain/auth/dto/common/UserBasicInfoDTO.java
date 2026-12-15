package com.assu.server.domain.auth.dto.common;

import com.assu.server.domain.common.entity.enums.Department;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "사용자 기본 정보")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserBasicInfoDTO(
        @Schema(description = "이름/업체명/단체명", example = "홍길동") String name,

        @Schema(description = "대학교", example = "숭실대학교") String university,

        @Schema(description = "단과대", example = "IT공과대학") String department,

        @Schema(description = "전공/학과", example = "소프트웨어학부") String major) {

    public static UserBasicInfoDTO of(String name, University university, Department department, Major major) {
        return new UserBasicInfoDTO(
                name,
                university != null ? university.getDisplayName() : null,
                department != null ? department.getDisplayName() : null,
                major != null ? major.getDisplayName() : null);
    }

    public static UserBasicInfoDTO nameOnly(String name) {
        return new UserBasicInfoDTO(name, null, null, null);
    }
}
