package com.assu.server.domain.partnership.controller;

import com.assu.server.domain.partnership.dto.AdminPartnershipCheckResponseDTO;
import com.assu.server.domain.partnership.dto.ManualPartnershipRequestDTO;
import com.assu.server.domain.partnership.dto.ManualPartnershipResponseDTO;
import com.assu.server.domain.partnership.dto.PartnerPartnershipCheckResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipDetailResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipDraftResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipFinalRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateRequestDTO;
import com.assu.server.domain.partnership.dto.PartnershipStatusUpdateResponseDTO;
import com.assu.server.domain.partnership.dto.PartnershipUsageResponseDTO;
import com.assu.server.domain.partnership.dto.SuspendedPaperResponseDTO;
import com.assu.server.domain.partnership.dto.WritePartnershipRequestDTO;
import com.assu.server.domain.partnership.dto.WritePartnershipResponseDTO;
import com.assu.server.domain.partnership.service.PartnershipService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Tag(name = "Partnership", description = "제휴 제안 API")
@RequiredArgsConstructor
@RequestMapping("/partnership")
@PreAuthorize("hasAnyRole('STUDENT','ADMIN','PARTNER')")
public class PartnershipController {

    private final PartnershipService partnershipService;

    @PostMapping("/usage")
    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_RECORD_USAGE)
    @Operation(
            summary = "제휴 사용내역 기록 API",
            description =
                    "# [v1.0 (2025-12-23)](https://clumsy-seeder-416.notion.site/2681197c19ed8052804eddd5a1f3ce96?source=copy_link)\n"
                            + "- 제휴 제공 화면 전에 호출되어 유저의 제휴 내역에 데이터를 기록합니다.\n"
                            + "- 인증 이후 제휴를 받았다는 때 서버의 데이터 기록을 요청하는 API \n"
                            + "- 개인 인증 케이스도 포함됩니다.\n\n"
                            + "**Request Body:**\n"
                            + "  - `storeId` (Long, required): 제휴 매장 ID\n"
                            + "  - `tableNumber` (String, required): 테이블 번호\n"
                            + "  - `adminName` (String, required): 관리자 이름\n"
                            + "  - `placeName` (String, required): 제휴 장소 이름\n"
                            + "  - `partnershipContent` (String, required): 제휴 내용\n"
                            + "  - `contentId` (Long, required): 제휴 컨텐츠 ID\n"
                            + "  - `discount` (Long, optional): 할인 금액\n"
                            + "  - `userIds` (List<Long>, optional): 인증 대상 유저 ID 목록. 요청자와 같은 그룹 인증 세션에서 인증한 유저만 기록됩니다.\n"
                            + "  - `sessionId` (Long, optional): 그룹 인증 세션 ID. 전달하면 세션 인증 완료자 전원을 기록하고 `userIds`는 무시합니다.\n\n"
                            + "**검증:**\n"
                            + "  - 요청자는 최근 30분 안에 해당 매장에서 개인/그룹 인증을 완료해야 합니다. 없으면 403(USAGE4005).\n"
                            + "  - 인증 한 건당 한 번만 기록됩니다. 같은 인증으로 다시 요청하면 기록·스탬프·주문 알림 없이 성공 응답합니다.\n"
                            + "  - 스탬프는 하루에 한 번만 적립되며, 오늘 이미 적립한 경우에도 제휴 이용은 기록됩니다.\n\n"
                            + "**Response:**\n"
                            + "  - 성공: 200 OK, `isSuccess=true`, `result.stampApplied`\n"
                            + "  - `stampApplied` (boolean): 이번 요청으로 요청자의 스탬프가 적립되면 true. 오늘 이미 적립했거나 같은 인증으로 다시 요청하면 false\n"
                            + "  - 실패: 적절한 에러 코드 및 메시지")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<BaseResponse<PartnershipUsageResponseDTO>> finalPartnershipRequest(
            @AuthenticationPrincipal PrincipalDetails pd, @RequestBody PartnershipFinalRequestDTO dto) {
        PartnershipUsageResponseDTO response = partnershipService.recordPartnershipUsage(dto, pd.getMember());

        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus.USER_PAPER_REQUEST_SUCCESS, response));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_CREATE_DRAFT)
    @Operation(
            summary = "제휴 제안서 초안 생성 API",
            description =
                    "# [v1.3 (2026-01-04)](https://clumsy-seeder-416.notion.site/2fe1197c19ed8043a511cc8ea005d5b4)\n"
                            + "- 관리자로 로그인한 상태에서 제안서 초안을 생성합니다.\n"
                            + "- 제안서를 작성할 제휴업체 ID 입력.\n"
                            + "\n**Request Body:**\n"
                            + "  - `CreateDraftRequest` 객체 (JSON, required)\n"
                            + "  - `partnerId` (Long): 제휴 제안서를 작성할 제휴업체 ID\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `CreateDraftResponse` 객체 반환.\n"
                            + "  - `paperId` (Long): 생성된 제안서 ID\n")
    @PostMapping("/proposal/draft")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<PartnershipDraftResponseDTO> createDraftPartnership(
            @RequestBody PartnershipDraftRequestDTO request, @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.createDraftPartnership(request, pd.getId()));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_CREATE_MANUAL)
    @Operation(
            summary = "제휴 제안서 수동 등록 API",
            description =
                    "# [v1.4 (2026-11-21)](https://clumsy-seeder-416.notion.site/2591197c19ed804785d9f58f95223048)\n"
                            + "- 관리자로 로그인한 상황에서 내용이 있는 제휴 제안서를 생성합니다.\n"
                            + "- 계약서 이미지 MultipartFile을 입력.\n"
                            + "- 주소 입력 시 장소 검색용 API에서 반환된 Map 객체의 내용을 selectedPlace에 입력.\n"
                            + "- options의 각 항목은 benefit(필수)과 benefitCondition, caution, minPeople로 작성.\n"
                            + "- 이외의 제휴 유형일 경우 anotherType을 true로 설정.\n"
                            + "- DB에 해당하는 store가 없다면 생성.\n"
                            + "- 해당하는 store가 INACTIVE 상태였다면 ACTIVE 상태로 변환.\n"
                            + "\n**Request Body:**\n"
                            + "  - `ManualPartnershipRequest` 객체 (JSON, required): 제안서 내용\n"
                            + "  - `storeName` (String): 가게 이름\n"
                            + "  - `selectedPlace` (JSON): 선택된 장소\n"
                            + "    - `placeId` (String): kakao place ID\n"
                            + "    - `name` (String): kakao place 이름\n"
                            + "    - `address` (String): 지번 주소\n"
                            + "    - `roadAddress` (String): 도로명 주소\n"
                            + "    - `latitude` (Double): 장소 위도\n"
                            + "    - `longitude` (Double): 장소 경도\n"
                            + "  - `storeDetailAddress` (String): 가게 상세주소\n"
                            + "  - `partnershipPeriodStart` (LocalDate): 제휴 시작일\n"
                            + "  - `partnershipPeriodEnd` (LocalDate): 제휴 마감일\n"
                            + "  - `options` (JSON): 제휴 옵션\n"
                            + "    - `benefitCondition` (String): 혜택 조건\n"
                            + "    - `benefit` (String): 혜택 내용 (필수)\n"
                            + "    - `caution` (String): 유의사항\n"
                            + "    - `minPeople` (Integer): 그룹 인증 최소 인원\n"
                            + "  - `contractImage` (MultipartFile, required): 계약서 이미지 파일\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `ManualPartnershipResponse` 객체 반환.\n"
                            + "  - `storeId` (Long): 가게 ID\n"
                            + "  - `storeCreated` (boolean): 가게가 DB에 생성되었는지 여부\n"
                            + "  - `storeActivated` (boolean): 가게가 재활성화되었는지 여부\n"
                            + "  - `status` (String): 제휴 제안서의 상태\n"
                            + "  - `contractImageUrl` (String): 계약서 파일 URL\n"
                            + "  - `partnership` (JSON): 제휴 제안서\n"
                            + "    - `partnershipId` (Long): 제안서 ID\n"
                            + "    - `partnershipPeriodStart` (LocalDate): 제휴 시작일\n"
                            + "    - `partnershipPeriodEnd` (LocalDate): 제휴 마감일\n"
                            + "    - `adminId` (Long): 관리자 ID\n"
                            + "    - `partnerId` (Long): 제휴업체 ID\n"
                            + "    - `storeId` (Long): 가게 ID\n"
                            + "    - `storeName` (String): 가게 이름\n"
                            + "    - `adminName` (String): 관리자 이름\n"
                            + "    - `isActivated` (ActivationStatus): 제안서 활성화 여부\n"
                            + "    - `options` (JSON): 제휴 옵션\n"
                            + "      - `benefitCondition` (String): 혜택 조건\n"
                            + "      - `benefit` (String): 혜택 내용 (필수)\n"
                            + "      - `caution` (String): 유의사항\n"
                            + "      - `minPeople` (Integer): 그룹 인증 최소 인원\n")
    @PostMapping(value = "/passivity", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<ManualPartnershipResponseDTO> createManualPartnership(
            @RequestPart("request") @Parameter @Valid ManualPartnershipRequestDTO request,
            @RequestPart(value = "contractImage")
                    @Parameter(
                            description = "계약서 이미지 파일",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                                            schema = @Schema(type = "string", format = "binary")))
                    MultipartFile contractImage,
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.createManualPartnership(request, pd.getId(), contractImage));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_UPDATE)
    @Operation(
            summary = "제휴 제안서 내용 수정 API",
            description =
                    "# [v1.4 (2026-11-21)](https://clumsy-seeder-416.notion.site/2371197c19ed80aa8468d2377ef8eac2)\n"
                            + "- 제안서 초안 또는 이미 작성된 제안서의 내용을 수정합니다.\n"
                            + "- options의 각 항목은 benefit(필수)과 benefitCondition, caution, minPeople로 작성.\n"
                            + "- 이외의 제휴 유형일 경우 anotherType을 true로 설정\n"
                            + "\n**Request Body:**\n"
                            + "  - `WritePartnershipRequest` 객체 (JSON, required): 수정 내용\n"
                            + "  - `paperId` (String): 이메일 주소\n"
                            + "  - `partnershipPeriodStart` (LocalDate): 제휴 시작일\n"
                            + "  - `partnershipPeriodEnd` (LocalDate): 제휴 마감일\n"
                            + "  - `options` (JSON): 제휴 옵션\n"
                            + "    - `benefitCondition` (String): 혜택 조건\n"
                            + "    - `benefit` (String): 혜택 내용 (필수)\n"
                            + "    - `caution` (String): 유의사항\n"
                            + "    - `minPeople` (Integer): 그룹 인증 최소 인원\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `WritePartnershipResponse` 객체 반환\n"
                            + "  - `partnershipId` (Long): 제안서 ID\n"
                            + "  - `partnershipPeriodStart` (LocalDate): 제휴 시작일\n"
                            + "  - `partnershipPeriodEnd` (LocalDate): 제휴 마감일\n"
                            + "  - `adminId` (Long): 관리자 ID\n"
                            + "  - `partnerId` (Long): 제휴업체 ID\n"
                            + "  - `storeId` (Long): 가게 ID\n"
                            + "  - `storeName` (String): 가게 이름\n"
                            + "  - `adminName` (String): 관리자 이름\n"
                            + "  - `isActivated` (ActivationStatus): 제안서 활성화 여부\n"
                            + "  - `options` (JSON): 제휴 옵션\n"
                            + "    - `benefitCondition` (String): 혜택 조건\n"
                            + "    - `benefit` (String): 혜택 내용 (필수)\n"
                            + "    - `caution` (String): 유의사항\n"
                            + "    - `minPeople` (Integer): 그룹 인증 최소 인원\n")
    @PatchMapping("/proposal")
    @PreAuthorize("hasAnyRole('ADMIN','PARTNER')")
    public BaseResponse<WritePartnershipResponseDTO> updatePartnership(
            @RequestBody @Valid WritePartnershipRequestDTO request, @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.updatePartnership(request, pd.getId(), pd.getRole()));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_UPDATE_STATUS)
    @Operation(
            summary = "제휴 상태 업데이트 API",
            description =
                    "# [v1.3 (2026-01-04)](https://clumsy-seeder-416.notion.site/SUSPEND-ACTIVE-INACTIVE-2371197c19ed805ab509f552817e823a)\n"
                            + "- 제휴 상태를 변경합니다.\n"
                            + "- 적용할 상태 입력 (ACTIVE/SUSPEND/INACTIVE).\n"
                            + "\n**Parameters:**\n"
                            + "  - `partnershipId` (Long, required): 상태를 적용할 제안서 ID\n"
                            + "\n**Request Body:**\n"
                            + "  - `UpdateRequest` 객체 (JSON, required)\n"
                            + "  - `status` (String): 제안서에 적용할 상태\n"
                            + "\n**상태 변경 규칙:**\n"
                            + "  - SUSPEND: 제휴업체만, ACTIVE: 학생회만, INACTIVE: 양쪽 모두, BLANK: 변경 불가 (403, PAPER_4005)\n"
                            + "  - INACTIVE(종료)된 제휴는 다른 상태로 바꿀 수 없음 (409, PAPER_4006)\n"
                            + "  - 제휴업체가 없는 수기 제휴는 변경 불가 (400, PAPER_4007)\n"
                            + "  - 현재 상태와 같은 상태를 요청하면 안내 메시지·알림 없이 성공 응답\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `UpdateResponse` 객체 반환.\n"
                            + "  - `partnershipId` (Long): 생성된 제안서 ID\n"
                            + "  - `prevStatus` (String): 제안서의 이전 상태\n"
                            + "  - `newStatus` (String): 제안서의 이전 상태\n"
                            + "  - `changedAt` (LocalDateTime): 상태 변경 시간\n")
    @PatchMapping("/{partnershipId}/status")
    @PreAuthorize("hasAnyRole('ADMIN','PARTNER')")
    public BaseResponse<PartnershipStatusUpdateResponseDTO> updatePartnershipStatus(
            @PathVariable("partnershipId") @Parameter(required = true) Long partnershipId,
            @RequestBody PartnershipStatusUpdateRequestDTO request,
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK,
                partnershipService.updatePartnershipStatus(partnershipId, request, pd.getId(), pd.getRole()));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_GET_DETAIL)
    @Operation(
            summary = "제휴 상세조회 API",
            description =
                    "# [v1.4 (2026-11-21)](https://clumsy-seeder-416.notion.site/2371197c19ed80cdac8beb2ffddb2f61)\n"
                            + "- 제휴 제안서의 내용을 조회합니다.\n"
                            + "- 적용할 상태 입력 (ACTIVE/SUSPEND/INACTIVE).\n"
                            + "\n**Parameters:**\n"
                            + "  - `partnershipId` (Long, required): 내용을 조회할 제안서 ID\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `GetPartnershipDetailResponse` 객체 반환.\n"
                            + "  - `partnershipId` (Long): 제안서 ID\n"
                            + "  - `updatedAt` (LocalDateTime): 업데이트된 시간\n"
                            + "  - `partnershipPeriodStart` (LocalDate): 제휴 시작일\n"
                            + "  - `partnershipPeriodEnd` (LocalDate): 제휴 마감일\n"
                            + "  - `adminId` (Long): 관리자 ID\n"
                            + "  - `partnerId` (Long): 제휴업체 ID\n"
                            + "  - `storeId` (Long): 가게 ID\n"
                            + "  - `options` (JSON): 제휴 옵션\n"
                            + "    - `benefitCondition` (String): 혜택 조건\n"
                            + "    - `benefit` (String): 혜택 내용 (필수)\n"
                            + "    - `caution` (String): 유의사항\n"
                            + "    - `minPeople` (Integer): 그룹 인증 최소 인원\n")
    @GetMapping("/{partnershipId}")
    public BaseResponse<PartnershipDetailResponseDTO> getPartnership(
            @PathVariable @Parameter(required = true) Long partnershipId,
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.getPartnership(partnershipId, pd.getId(), pd.getRole()));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_DELETE)
    @Operation(
            summary = "제휴 제안서 삭제 API",
            description =
                    "# [v1.3 (2026-01-04)](https://clumsy-seeder-416.notion.site/2fe1197c19ed80e58d30c469e4ba3146)\n"
                            + "- paperId와 관련된 모든 내용을 삭제합니다.\n"
                            + "- 성공 시 200(OK) 반환.\n"
                            + "\n**Parameters:**\n"
                            + "  - `paperId` (Long, required): 삭제할 제안서 ID\n")
    @DeleteMapping("/proposal/delete/{paperId}")
    @PreAuthorize("hasAnyRole('ADMIN','PARTNER')")
    public BaseResponse<Void> deletePartnership(
            @PathVariable @Parameter(required = true) Long paperId, @AuthenticationPrincipal PrincipalDetails pd) {
        partnershipService.deletePartnership(paperId, pd.getId(), pd.getRole());
        return BaseResponse.onSuccess(SuccessStatus._OK, null);
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_DELETE_SUSPENDED)
    @Operation(
            summary = "대기 중인 제휴 계약서 삭제 API",
            description = "- 관리자 관점에서 대기 중(SUSPEND) 상태인 제휴 계약서를 삭제합니다.\n" + "- 로그인한 관리자의 ID와 계약서의 관리자 ID가 일치해야 합니다.\n"
                    + "- 계약서의 상태가 SUSPEND(대기 중)여야 삭제가 가능합니다.\n")
    @DeleteMapping("/suspended/{paperId}")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<Void> deleteSuspendedPaper(
            @PathVariable @Parameter(required = true) Long paperId, @AuthenticationPrincipal PrincipalDetails pd) {
        partnershipService.deleteSuspendedPaper(paperId, pd.getId());
        return BaseResponse.onSuccess(SuccessStatus._OK, null);
    }

    @Operation(
            summary = "제휴 중인 가게 조회 API",
            description =
                    "# [v1.4 (2026-11-21)](https://clumsy-seeder-416.notion.site/_-2241197c19ed81b1b9adf724adc4600c)\n"
                            + "- 현재 로그인한 관리자와 제휴 중인 가게를 조회합니다.\n"
                            + "- 전체를 조회하려면 all을 true로, 가장 최근 두 건을 조회하려면 all을 false로 설정.\n"
                            + "\n**Parameters:**\n"
                            + "  - `all` (boolean, required): 조회 옵션\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `WritePartnershipResponse` 객체 반환.\n"
                            + "  - `partnershipId` (Long): 제안서 ID\n"
                            + "  - `partnershipPeriodStart` (LocalDate): 제휴 시작일\n"
                            + "  - `partnershipPeriodEnd` (LocalDate): 제휴 마감일\n"
                            + "  - `adminId` (Long): 관리자 ID\n"
                            + "  - `partnerId` (Long): 제휴업체 ID\n"
                            + "  - `storeId` (Long): 가게 ID\n"
                            + "  - `storeName` (String): 가게 이름\n"
                            + "  - `adminName` (String): 관리자 이름\n"
                            + "  - `isActivated` (ActivationStatus): 제안서 활성화 여부\n"
                            + "  - `options` (JSON): 제휴 옵션\n"
                            + "    - `benefitCondition` (String): 혜택 조건\n"
                            + "    - `benefit` (String): 혜택 내용 (필수)\n"
                            + "    - `caution` (String): 유의사항\n"
                            + "    - `minPeople` (Integer): 그룹 인증 최소 인원\n")
    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<Page<WritePartnershipResponseDTO>> listForAdmin(
            @ParameterObject @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable,
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.listPartnershipsForAdmin(pageable, pd.getId()));
    }

    @Operation(
            summary = "제휴 중인 관리자 조회 API",
            description =
                    "# [v1.4 (2026-11-21)](https://clumsy-seeder-416.notion.site/_-24f1197c19ed802784fddadbbd3ea2c6)\n"
                            + "- 현재 로그인한 제휴업체와 제휴 중인 관리자를 조회합니다.\n"
                            + "- 전체를 조회하려면 all을 true로, 가장 최근 두 건을 조회하려면 all을 false로 설정.\n"
                            + "\n**Parameters:**\n"
                            + "  - `all` (boolean, required): 조회 옵션\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `WritePartnershipResponse` 객체 반환.\n"
                            + "  - `partnershipId` (Long): 제안서 ID\n"
                            + "  - `partnershipPeriodStart` (LocalDate): 제휴 시작일\n"
                            + "  - `partnershipPeriodEnd` (LocalDate): 제휴 마감일\n"
                            + "  - `adminId` (Long): 관리자 ID\n"
                            + "  - `partnerId` (Long): 제휴업체 ID\n"
                            + "  - `storeId` (Long): 가게 ID\n"
                            + "  - `storeName` (String): 가게 이름\n"
                            + "  - `adminName` (String): 관리자 이름\n"
                            + "  - `isActivated` (ActivationStatus): 제안서 활성화 여부\n"
                            + "  - `options` (JSON): 제휴 옵션\n"
                            + "    - `benefitCondition` (String): 혜택 조건\n"
                            + "    - `benefit` (String): 혜택 내용 (필수)\n"
                            + "    - `caution` (String): 유의사항\n"
                            + "    - `minPeople` (Integer): 그룹 인증 최소 인원\n")
    @GetMapping("/partner")
    @PreAuthorize("hasRole('PARTNER')")
    public BaseResponse<Page<WritePartnershipResponseDTO>> listForPartner(
            @ParameterObject @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable,
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.listPartnershipsForPartner(pageable, pd.getId()));
    }

    @Operation(
            summary = "대기 중인 제휴 계약서 조회 API",
            description =
                    "# [v1.3 (2026-01-04)](https://clumsy-seeder-416.notion.site/_-24f1197c19ed802784fddadbbd3ea2c6)\n"
                            + "- 현재 로그인한 관리자와 제휴 중인 제안서 중 SUSPEND 상태인 제안서를 모두 조회합니다.\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `SuspendedPaper` 객체 반환.\n"
                            + "  - `paperId` (Long): 제안서 ID\n"
                            + "  - `partnerName` (String): 제휴업체 이름\n"
                            + "  - `createdAt` (LocalDateTime): 제휴 생성 일자\n")
    @GetMapping("/suspended")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<List<SuspendedPaperResponseDTO>> suspendPartnership(
            @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(SuccessStatus._OK, partnershipService.getSuspendedPapers(pd.getId()));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_CHECK_WITH_PARTNER)
    @Operation(
            summary = "채팅방 내 제휴 확인 API",
            description =
                    "# [v1.3 (2026-01-04)](https://clumsy-seeder-416.notion.site/_-31f1197c19ed8017bceced3b3d65c0d7?source=copy_link)\n"
                            + "- 현재 로그인한 관리자와 파라미터로 받은 partnerId를 가진 제휴업체 간에 제휴를 조회합니다.\n"
                            + "- 비활성화 되지 않은 가장 최근 제휴 1건 조회.\n"
                            + "\n**Parameters:**\n"
                            + "  - `partnerId` (Long, required): 제휴업체 ID\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `AdminPartnershipWithPartnerResponse` 객체 반환.\n"
                            + "  - `paperId` (Long): 제안서 ID\n"
                            + "  - `isPartnered` (boolean): 제휴 여부\n"
                            + "  - `status` (String): 제휴 상태\n"
                            + "  - `partnerId` (Long): 제휴업체 ID\n"
                            + "  - `partnerName` (String): 제휴업체 이름\n"
                            + "  - `partnerAddress` (String): 제휴업체 주소\n")
    @GetMapping("/check/admin/{partnerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<AdminPartnershipCheckResponseDTO> checkAdminPartnership(
            @PathVariable @Parameter(required = true) Long partnerId, @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.checkPartnershipWithPartner(pd.getId(), partnerId));
    }

    @ApiErrorCodeExamples(SwaggerErrorCodes.PARTNERSHIP_CHECK_WITH_ADMIN)
    @Operation(
            summary = "채팅방 내 제휴 확인 API(제휴업체용)",
            description =
                    "# [v1.3 (2026-01-04)](https://clumsy-seeder-416.notion.site/2fe1197c19ed8078af77d65bfcc09087)\n"
                            + "- 현재 로그인한 제휴업체와 파라미터로 받은 adminId를 가진 관리자 간에 제휴를 조회합니다.\n"
                            + "- 비활성화 되지 않은 가장 최근 제휴 1건 조회.\n"
                            + "\n**Parameters:**\n"
                            + "  - `adminId` (Long, required): 관리자 ID\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)과 `PartnerPartnershipWithAdminResponse` 객체 반환.\n"
                            + "  - `paperId` (Long): 제안서 ID\n"
                            + "  - `isPartnered` (boolean): 제휴 여부\n"
                            + "  - `status` (String): 제휴 상태\n"
                            + "  - `adminId` (Long): 관리자 ID\n"
                            + "  - `adminName` (String): 관리자 이름\n"
                            + "  - `adminAddress` (String): 관리자 주소\n")
    @GetMapping("/check/partner/{adminId}")
    @PreAuthorize("hasRole('PARTNER')")
    public BaseResponse<PartnerPartnershipCheckResponseDTO> checkPartnerPartnership(
            @PathVariable @Parameter(required = true) Long adminId, @AuthenticationPrincipal PrincipalDetails pd) {
        return BaseResponse.onSuccess(
                SuccessStatus._OK, partnershipService.checkPartnershipWithAdmin(pd.getId(), adminId));
    }
}
