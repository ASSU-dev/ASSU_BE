package com.assu.server.domain.auth.dto.profile;

import com.assu.server.domain.common.entity.enums.Department;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import io.swagger.v3.oas.annotations.media.Schema;
import org.locationtech.jts.geom.Point;

@Schema(description = "가입·복구 시 저장할 학생회 프로필")
public record AdminProfileDTO(
        @Schema(description = "단체명", example = "IT대 학생회") String name,

        @Schema(description = "휴대폰 번호", example = "01012345678")
        String phoneNum,

        @Schema(description = "사무실 주소", example = "서울특별시 동작구 상도로 369")
        String officeAddress,

        @Schema(description = "상세 주소", example = "정보과학관 101호")
        String detailAddress,

        @Schema(description = "서명 이미지 S3 키", example = "admins/1/sign/abc.png")
        String signImageUrl,

        @Schema(description = "전공/학과", example = "SOFTWARE") Major major,
        @Schema(description = "단과대", example = "IT") Department department,
        @Schema(description = "대학교", example = "SSU") University university,
        @Schema(description = "좌표 (SRID 4326)") Point point,
        @Schema(description = "위도", example = "37.50") Double latitude,
        @Schema(description = "경도", example = "126.96") Double longitude) {}
