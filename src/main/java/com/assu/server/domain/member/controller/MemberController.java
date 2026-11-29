package com.assu.server.domain.member.controller;

import com.assu.server.domain.member.dto.ProfileImageResponseDTO;
import com.assu.server.domain.member.service.ProfileImageService;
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
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Member", description = "멤버 API")
@RestController
@RequestMapping("/members")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT','ADMIN','PARTNER')")
public class MemberController {

    private final ProfileImageService profileImageService;

    @Operation(
            summary = "프로필 이미지 업로드/교체 API",
            description =
                    "# [v1.0 (2025-09-15)](https://clumsy-seeder-416.notion.site/26f1197c19ed8031bc50e3571e8ea18f?source=copy_link)\n"
                            + "- `multipart/form-data`로 프로필 이미지를 업로드합니다.\n"
                            + "- 기존 이미지가 있으면 S3에서 삭제 후 새 이미지로 교체합니다.\n\n"
                            + "**Request Parts:**\n"
                            + "- `image` (MultipartFile, required): 프로필 이미지 파일\n"
                            + "  - 지원 형식: JPG, PNG, WEBP 등\n"
                            + "  - 최대 파일 크기 제한 있음\n\n"
                            + "**Response:**\n"
                            + "- 성공 시 200(OK)와 업로드된 이미지 key 반환\n"
                            + "- 400(BAD_REQUEST): 지원하지 않는 파일 형식 또는 파일 크기 초과\n"
                            + "- 401(UNAUTHORIZED): 인증되지 않은 사용자\n"
                            + "- 500(INTERNAL_SERVER_ERROR): S3 업로드 실패")
    @ApiErrorCodeExamples(SwaggerErrorCodes.MEMBER_UPLOAD_PROFILE_IMAGE)
    @PutMapping(value = "/me/profile-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BaseResponse<ProfileImageResponseDTO> uploadOrReplaceProfileImage(
            @AuthenticationPrincipal PrincipalDetails pd,
            @RequestPart("image")
                    @Parameter(
                            description = "프로필 이미지 파일 (jpg/png/webp 등)",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                                            schema = @Schema(type = "string", format = "binary")))
                    MultipartFile image) {
        String key = profileImageService.updateProfileImage(pd.getMemberId(), image);
        return BaseResponse.onSuccess(SuccessStatus._OK, new ProfileImageResponseDTO(key));
    }

    @Operation(
            summary = "프로필 이미지 조회 API",
            description =
                    "# [v1.0 (2025-09-18)](https://clumsy-seeder-416.notion.site/2711197c19ed8039bbe2c48380c9f4c8?source=copy_link)\n"
                            + "- 로그인한 사용자의 프로필 이미지 presigned URL을 반환합니다.\n"
                            + "- 반환된 URL은 일정 시간 동안만 유효합니다.\n"
                            + "- 프로필 이미지가 없는 경우 null 반환\n\n"
                            + "**Response:**\n"
                            + "- 성공 시 200(OK)와 presigned URL 반환\n"
                            + "- URL 유효 시간: 10분\n"
                            + "- 401(UNAUTHORIZED): 인증되지 않은 사용자\n"
                            + "- 500(INTERNAL_SERVER_ERROR): S3 presigned URL 생성 실패")
    @ApiErrorCodeExamples(SwaggerErrorCodes.MEMBER_GET_PROFILE_IMAGE)
    @GetMapping("/me/profile-image")
    public BaseResponse<ProfileImageResponseDTO> getProfileImage(@AuthenticationPrincipal PrincipalDetails pd) {
        String url = profileImageService.getProfileImageUrl(pd.getMemberId());
        return BaseResponse.onSuccess(SuccessStatus._OK, new ProfileImageResponseDTO(url));
    }

    @Operation(
            summary = "프로필 이미지 삭제 API",
            description =
                    "# [v1.0 (2025-09-18)](https://clumsy-seeder-416.notion.site/2dc1197c19ed809cb813f74a1b4c5c26?source=copy_link)\n"
                            + "- 로그인한 사용자의 프로필 이미지를 삭제합니다.\n"
                            + "- S3에서 이미지 파일을 완전히 삭제합니다.\n"
                            + "- 삭제 후 프론트에서 기본 이미지를 표시합니다.\n\n"
                            + "**Response:**\n"
                            + "- 성공 시 200(OK)와 성공 메시지 반환\n"
                            + "- 401(UNAUTHORIZED): 인증되지 않은 사용자\n"
                            + "- 404(NOT_FOUND): 삭제할 프로필 이미지가 없음\n"
                            + "- 500(INTERNAL_SERVER_ERROR): S3 삭제 실패")
    @ApiErrorCodeExamples(SwaggerErrorCodes.MEMBER_DELETE_PROFILE_IMAGE)
    @DeleteMapping("/me/profile-image")
    public BaseResponse<String> deleteProfileImage(@AuthenticationPrincipal PrincipalDetails pd) {
        profileImageService.deleteProfileImage(pd.getId());
        return BaseResponse.onSuccess(SuccessStatus._OK, "프로필 이미지가 삭제되었습니다.");
    }
}
