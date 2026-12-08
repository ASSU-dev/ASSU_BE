package com.assu.server.domain.certification.controller;

import com.assu.server.domain.certification.dto.CertificationGroupRequestDTO;
import com.assu.server.domain.certification.dto.CertificationPersonalRequestDTO;
import com.assu.server.domain.certification.dto.CertificationResponseDTO;
import com.assu.server.domain.certification.dto.CertificationSessionResponseDTO;
import com.assu.server.domain.certification.service.CertificationService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Certification", description = "QR인증 API")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
public class CertificationController {

    private final CertificationService certificationService;

    @PostMapping("/certification/session")
    @Operation(
            summary = "세션 정보 요청 API",
            description =
                    "# [v1.0 (2025-09-09)](https://www.notion.so/22b1197c19ed80bb8484d99cc6ce715b?source=copy_link)\n"
                            + "- `multipart/form-data`로 호출합니다.\n"
                            + "- 파트: `payload`(JSON, CertificationRequest.groupRequest)\n"
                            + "- 처리: 정보 바탕으로 sessionManager에 session생성\n"
                            + "- 성공 시 201(Created)과 생성된 memberId 반환.\n"
                            + "\n**Request Parts:**\n"
                            + "  - `request` (JSON, required): `CertificationRequest.groupRequest` 객체\n"
                            + "  - `people` (Integer, required): 인증이 필요한 인원\n"
                            + "  - `storeId` (Long, required): 스토어 id\n"
                            + "  - `adminId` (Long, required): 관리자 id\n"
                            + "  - `tableNumber` (Integer, required): 테이블 넘버\n"
                            + "  - `contentId` (Long, optional): 인증하려는 제휴 내용 ID. 전달하면 세션 상세 조회에서 혜택 정보를 받을 수 있으며, 매장·학생회와 일치하지 않으면 404\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 201(Created)와 sessionId, adminId 반환")
    public ResponseEntity<BaseResponse<CertificationResponseDTO>> getSessionId(
            @AuthenticationPrincipal PrincipalDetails pd, @RequestBody CertificationGroupRequestDTO dto) {

        CertificationResponseDTO result = certificationService.getSessionId(dto, pd.getMember());

        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus.GROUP_SESSION_CREATE, result));
    }

    @GetMapping("/certification/session/{sessionId}")
    @Operation(
            summary = "그룹 인증 세션 상세 조회 API",
            description = "- QR로 진입한 참여자가 인증 전에 매장과 혜택 정보를 확인하기 위한 API입니다.\n" + "- 조회만 하며 인증 인원에는 영향을 주지 않습니다.\n"
                    + "- 로그인 필요 (STUDENT)\n\n"
                    + "**Path Variable:**\n"
                    + "  - `sessionId` (Long, required): QR의 세션 ID\n\n"
                    + "**Response:**\n"
                    + "  - `sessionId`, `storeId`, `storeName`, `peopleNumber`(필요 인원), `currentCount`(현재 인원)\n"
                    + "  - `partnershipContent`: `GET /store/{storeId}/papers`의 partnershipContents 항목과 같은 구조. 세션 생성 시 contentId를 보내지 않았다면 null\n\n"
                    + "**Error Cases:**\n"
                    + "  - 404 SESSION4001: 존재하지 않거나 만료된 세션")
    public ResponseEntity<BaseResponse<CertificationSessionResponseDTO>> getSession(@PathVariable Long sessionId) {
        CertificationSessionResponseDTO result = certificationService.getSession(sessionId);

        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus._OK, result));
    }

    @DeleteMapping("/certification/session/{sessionId}")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CERTIFICATION_EXPIRE_SESSION)
    @Operation(
            summary = "그룹 인증 세션 만료 API",
            description = "세션 생성자만 인증 세션을 즉시 만료시킬 수 있습니다. 만료 후 해당 세션으로 들어오는 인증 요청은 거절됩니다.")
    public ResponseEntity<BaseResponse<Void>> expireSession(
            @PathVariable Long sessionId, @AuthenticationPrincipal PrincipalDetails pd) {
        certificationService.expireSession(sessionId, pd.getMember());

        return ResponseEntity.ok(BaseResponse.onSuccessWithoutData(SuccessStatus._OK));
    }

    @PostMapping("/certification/personal")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CERTIFICATION_PERSONAL)
    @Operation(
            summary = "개인 인증 요청 API",
            description =
                    "# [v1.0 (2025-09-09)](https://clumsy-seeder-416.notion.site/2471197c19ed80fd9a8dcc43fb938a5d?source=copy_link)\n"
                            + "- 개인 단위 인증을 위한 API입니다.\n"
                            + "- 그룹 인증이 아닌 경우, 통계 및 제휴 이력 적재를 목적으로 사용됩니다.\n"
                            + "- 가게별 제휴 조회 시 `minPeople` 값이 null 인 경우 호출됩니다.\n"
                            + "\n**Request Body:**\n"
                            + "  - `storeId` (Long, required): 인증이 발생한 스토어 ID\n"
                            + "  - `adminId` (Long, required): 인증을 요청한 관리자 ID\n"
                            + "  - `tableNumber` (Integer, required): 인증이 발생한 테이블 번호\n"
                            + "\n**Authentication:**\n"
                            + "  - 로그인된 사용자 인증 정보 필요 (`@AuthenticationPrincipal`)\n"
                            + "\n**Processing:**\n"
                            + "  - 전달받은 정보 기반으로 개인 인증 이력 저장\n"
                            + "  - 세션 생성은 하지 않음\n"
                            + "\n**Response:**\n"
                            + "  - 성공 시 200(OK)\n"
                            + "  - 성공 메시지 반환")
    public ResponseEntity<BaseResponse<String>> personalCertification(
            @AuthenticationPrincipal PrincipalDetails pd, @RequestBody CertificationPersonalRequestDTO dto) {
        certificationService.certificatePersonal(dto, pd.getMember());

        return ResponseEntity.ok(BaseResponse.onSuccess(SuccessStatus.PERSONAL_CERTIFICATION_SUCCESS, "null"));
    }
}
