package com.assu.server.domain.student.controller;

import com.assu.server.domain.store.entity.enums.StoreCategory;
import com.assu.server.domain.student.dto.StudentHomeResponseDTO;
import com.assu.server.domain.student.dto.StudentProfileResponseDTO;
import com.assu.server.domain.student.dto.StudentResponseDTO;
import com.assu.server.domain.student.service.StudentService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Student", description = "학생 API")
@RequiredArgsConstructor
@RequestMapping("/students")
@PreAuthorize("hasRole('STUDENT')")
public class StudentController {

    private final StudentService studentService;

    @GetMapping("/partnerships/{year}/{month}")
    @Operation(
            summary = "월별 제휴 사용내역 조회 API",
            description =
                    "# [v1.0 (2025-09-09)](https://www.notion.so/_-2241197c19ed8134bd49d8841e841634?source=copy_link)\n"
                            + "- `multipart/form-data`로 호출합니다.\n"
                            + "\n**Request Parts:**\n"
                            + "  - `year` (Integer, required): 년도\n"
                            + "  - `month` (Long, required): 월\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 partnership Usage 내역 반환 \n"
                            + "  - 해당 storeId, storeName 반환"
                            + "  - 해당 월에 사용한 제휴 수 반환")
    public ResponseEntity<BaseResponse<StudentResponseDTO.MyPartnership>> getMyPartnership(
            @PathVariable int year, @PathVariable int month, @AuthenticationPrincipal PrincipalDetails pd) {
        StudentResponseDTO.MyPartnership result = studentService.getMyPartnership(pd.getId(), year, month);

        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus.PARTNERSHIP_HISTORY_SUCCESS, result));
    }

    @GetMapping("/usage")
    @Operation(
            summary = "리뷰되지 않은 제휴 사용내역 조회 API",
            description =
                    "# [v1.0 (2025-09-10)](https://www.notion.so/_-24c1197c19ed809a9d81e8f928e8355f?source=copy_link)\n"
                            + "- `multipart/form-data`로 호출합니다.\n"
                            + "\n**Request:**\n"
                            + "  - page : (Int, required) 이상의 정수 \n"
                            + "  - size : (Int, required) 기본 값 10 \n"
                            + "  - sort : (String, required) createdAt/desc 문자열로 입력\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 리뷰 되지 않은 partnership Usage 내역 반환 \n"
                            + "  - StudentResponseTO.UsageDetailDTO 객체 반환 \n")
    public ResponseEntity<BaseResponse<Page<StudentResponseDTO.UsageDetail>>> getUnreviewedUsage(
            @AuthenticationPrincipal PrincipalDetails pd, @ParameterObject Pageable pageable) {
        return ResponseEntity.ok(BaseResponse.onSuccess(
                SuccessStatus.UNREVIEWED_HISTORY_SUCCESS, studentService.getUnreviewedUsage(pd.getId(), pageable)));
    }

    @Operation(
            summary = "사용자 스탬프 개수 조회 API",
            description =
                    "# [v1.0 (2025-09-09)](https://www.notion.so/2691197c19ed805c980dd546adee9301?source=copy_link)\n"
                            + "- `multipart/form-data`로 호출합니다.\n"
                            + "- login 필요 "
                            + "\n**Response:**\n"
                            + "  - stamp 개수 반환 \n")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STUDENT_GET_STAMP)
    @GetMapping("/stamp")
    public BaseResponse<StudentResponseDTO.CheckStampResponseDTO> getStamp(
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(SuccessStatus._OK, studentService.getStamp(pd.getId()));
    }

    @Operation(
            summary = "스탬프 적립 및 이벤트 응모 API",
            description =
                    "# [v1.0 (2026-02-23)](https://clumsy-seeder-416.notion.site/3101197c19ed80b5b47eceb202535469)\n"
                            + "- 스탬프가 10개가 되는 시점에 자동으로 응모및 알림")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STUDENT_EARN_STAMP)
    @PostMapping("/stamp")
    public BaseResponse<String> earnStamp(@AuthenticationPrincipal PrincipalDetails pd) {
        studentService.addStamp(pd.getId());
        return BaseResponse.onSuccess(SuccessStatus._OK, "스탬프 적립 성공");
    }

    @Operation(
            summary = "사용자의 이용 가능한 제휴 조회 API",
            description =
                    "# [v1.2 (2026-11-21)](https://clumsy-seeder-416.notion.site/API-29c1197c19ed8030b1f5e2a744416651?source=copy_link)\n"
                            + "- 현재 로그인한 사용자가 이용 가능한 제휴 목록을 조회합니다.\n"
                            + "- 활성 상태인 제휴만 반환합니다.\n\n"
                            + "**Request Parameters:**\n"
                            + "- `all` (Boolean, optional): 전체 조회 여부 - 기본값: false\n"
                            + "  - true: 모든 이용 가능한 제휴 조회\n"
                            + "  - false: 최대 2개만 조회\n"
                            + "- `storeCategory` (StoreCategory, optional): 카테고리 필터 - 미입력 시 전체 조회\n\n"
                            + "**Response:**\n"
                            + "- 성공 시 200(OK)와 이용 가능한 제휴 목록 반환\n"
                            + "- 401(UNAUTHORIZED): 인증되지 않은 사용자\n"
                            + "- 404(NOT_FOUND): 사용자 정보를 찾을 수 없음")
    @GetMapping("/usable")
    public BaseResponse<List<StudentResponseDTO.UsablePartnershipDTO>> getUsablePartnership(
            @AuthenticationPrincipal PrincipalDetails pd,
            @RequestParam(name = "all", defaultValue = "false") boolean all,
            @RequestParam(required = false) StoreCategory storeCategory,
            @RequestParam(required = false) Long adminId) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, studentService.getUsablePartnership(pd.getId(), all, storeCategory, adminId));
    }

    @Operation(
            summary = "사용자의 추천 제휴 조회 API",
            description =
                    "# [v1.1 (2026-11-21)](https://clumsy-seeder-416.notion.site/3cd1197c19ed800b86f5ed255f91caf1?source=copy_link)\n"
                            + "- 현재 로그인한 사용자가 이용 가능한 제휴 중 최대 14개를 랜덤으로 반환합니다.\n"
                            + "- 활성 상태인 제휴만 포함됩니다.\n\n"
                            + "**Response:**\n"
                            + "- 성공 시 200(OK)와 추천 제휴 목록(최대 14개) 반환\n"
                            + "- 401(UNAUTHORIZED): 인증되지 않은 사용자\n"
                            + "- 404(NOT_FOUND): 사용자 정보를 찾을 수 없음")
    @GetMapping("/recommend/carousel")
    public BaseResponse<List<StudentResponseDTO.RecommendCarouselDTO>> getRecommendCarouselPartnership(
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(SuccessStatus._OK, studentService.getRecommendCarouselPartnership(pd.getId()));
    }

    @Operation(
            summary = "로그인한 학생 프로필/학적 정보 조회 API",
            description = "- 현재 로그인한 학생의 학번, 대학교, 단과대, 학과/전공, 과정/학적 상태, 학년/학기 등의 프로필 정보를 조회합니다.\n\n" + "**Response:**\n"
                    + "- 성공 시 200(OK)와 학생 학적 정보(`StudentProfileResponseDTO`) 반환\n"
                    + "- 401(UNAUTHORIZED): 인증되지 않은 사용자\n"
                    + "- 404(NOT_FOUND): 사용자 정보를 찾을 수 없음")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STUDENT_GET_PROFILE)
    @GetMapping("/info")
    public BaseResponse<StudentProfileResponseDTO> getStudentProfile(@AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(SuccessStatus._OK, studentService.getStudentProfile(pd.getId()));
    }

    @Operation(
            summary = "학생 맞춤 큐레이션 추천 제휴 조회 API",
            description = "- 학생 홈 화면에 노출될 상단 추천 제휴(추천 업체/할인 내용) 및 맞춤형 큐레이션 리스트(2개 그룹 x 2개 업체)를 조회합니다.\n"
                    + "- 큐레이션 섹션 제목의 {name}은 로그인한 학생의 이름으로 자동 치환되어 반환됩니다.\n\n"
                    + "**Response:**\n"
                    + "- 성공 시 200(OK)와 큐레이션 추천 정보(`StudentHomeResponseDTO`) 반환\n"
                    + "- 401(UNAUTHORIZED): 인증되지 않은 사용자\n"
                    + "- 404(NOT_FOUND): 학생 정보를 찾을 수 없음")
    @ApiErrorCodeExamples(SwaggerErrorCodes.STUDENT_GET_HOME_CURATION)
    @GetMapping("/recommend/curation")
    public BaseResponse<StudentHomeResponseDTO> getRecommendCuration(@AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(SuccessStatus._OK, studentService.getStudentHome(pd.getId()));
    }
}
