package com.assu.server.domain.chat.controller;

import com.assu.server.domain.chat.dto.BlockRequestDTO;
import com.assu.server.domain.chat.dto.BlockResponseDTO;
import com.assu.server.domain.chat.dto.ChatRequestDTO;
import com.assu.server.domain.chat.dto.ChatResponseDTO;
import com.assu.server.domain.chat.dto.ChatRoomListResultDTO;
import com.assu.server.domain.chat.dto.MessageHandlingResultDTO;
import com.assu.server.domain.chat.service.BlockService;
import com.assu.server.domain.chat.service.ChatService;
import com.assu.server.global.apiPayload.BaseResponse;
import com.assu.server.global.apiPayload.code.status.SuccessStatus;
import com.assu.server.global.apiPayload.code.status.SwaggerErrorCodes;
import com.assu.server.global.exception.annotation.ApiErrorCodeExamples;
import com.assu.server.global.util.PrincipalDetails;
import com.assu.server.global.util.WebSocketBroadcaster;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@Tag(name = "Chatting", description = "채팅 API")
@RequiredArgsConstructor
@RequestMapping("/chat")
public class ChatController {
    private final ChatService chatService;
    private final BlockService blockService;
    private final WebSocketBroadcaster webSocketBroadcaster;

    @Operation(
            summary = "채팅방 생성 API",
            description =
                    "# [v1.0 (2025-08-05)](https://clumsy-seeder-416.notion.site/2241197c19ed80c38871ec77deced713)\n"
                            + "- 채팅방을 생성합니다.\n"
                            + "\n**Request Body:**\n"
                            + "- adminId (Long, required): 관리자 ID\n"
                            + "- partnerId (Long, required) 제휴업체 ID\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CHAT_CREATE_ROOM)
    @PostMapping("/rooms")
    public BaseResponse<ChatResponseDTO.CreateChatRoomResponseDTO> createChatRoom(
            @AuthenticationPrincipal PrincipalDetails pd,
            @RequestBody ChatRequestDTO.CreateChatRoomRequestDTO request) {
        Long memberId = pd.getMember().getId();
        return BaseResponse.onSuccess(SuccessStatus._OK, chatService.createChatRoom(request, memberId));
    }

    @Operation(
            summary = "채팅방 목록 조회 API",
            description =
                    "# [v1.0 (2025-08-05)](https://clumsy-seeder-416.notion.site/API-1d71197c19ed819f8f70fb437e9ce62b?p=2241197c19ed816993c3c5ae17d6f099&pm=s)\n"
                            + "- 채팅방 목록을 조회합니다.\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @GetMapping("/rooms")
    public BaseResponse<List<ChatRoomListResultDTO>> getChatRoomList(@AuthenticationPrincipal PrincipalDetails pd) {
        Long memberId = pd.getMember().getId();
        return BaseResponse.onSuccess(SuccessStatus._OK, chatService.getChatRoomList(memberId));
    }

    @Operation(
            summary = "채팅 API",
            description =
                    "# [v1.0 (2025-08-05)](https://clumsy-seeder-416.notion.site/2241197c19ed800eab45c35073761c97?v=2241197c19ed8134b64f000cc26c5d31&p=2371197c19ed80968342e2bc8fe88cee&pm=s)\n"
                            + "- 메시지를 전송합니다.\n"
                            + "\n**Request:**\n"
                            + "- roomId (Long, required): 채팅방 ID\n"
                            + "- senderId (Long, required): 발신자 ID\n"
                            + "- receiverId (Long, required): 수신자 ID\n"
                            + "- message (String, required): 메시지\n")
    @MessageMapping("/send")
    public void handleMessage(@Payload ChatRequestDTO.ChatMessageRequestDTO request, Principal principal) {
        log.info(
                "[STOMP SEND] roomId={}, senderId={}, receiverId={}",
                request.roomId(),
                request.senderId(),
                request.receiverId());
        Long authenticatedMemberId = ((PrincipalDetails) ((Authentication) principal).getPrincipal()).getId();
        // 1. 서비스 호출
        MessageHandlingResultDTO result = chatService.handleMessage(request, authenticatedMemberId);
        // 2. [항상 전송] 채팅방 메시지 전송
        webSocketBroadcaster.send("/sub/chat/" + request.roomId(), result.sendMessageResponseDTO());
        // 3. [조건부 전송] 채팅방 목록 업데이트 전송
        if (result.hasRoomUpdates()) {
            webSocketBroadcaster.send("/sub/chat/list/" + result.receiverId(), result.chatRoomUpdateDTO());
        }
    }

    @Operation(
            summary = "메시지 읽음 처리 API",
            description =
                    "# [v1.0 (2025-08-05)](https://clumsy-seeder-416.notion.site/2241197c19ed800eab45c35073761c97?v=2241197c19ed8134b64f000cc26c5d31&p=2241197c19ed81ffa771cb18ab157b54&pm=s)\n"
                            + "- 메시지를 읽음처리합니다.\n"
                            + "\n**Path Variable:**\n"
                            + "- roomId (Long, required): 채팅방 ID\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @PatchMapping("/rooms/{roomId}/read")
    public BaseResponse<ChatResponseDTO.ReadMessageResponseDTO> readMessage(
            @AuthenticationPrincipal PrincipalDetails pd, @PathVariable Long roomId) {
        Long memberId = pd.getMember().getId();
        ChatResponseDTO.ReadMessageResponseDTO response = chatService.readMessage(roomId, memberId);
        return BaseResponse.onSuccess(SuccessStatus._OK, response);
    }

    @Operation(
            summary = "채팅방 상세 조회 API",
            description =
                    "# [v1.0 (2025-08-05)](https://clumsy-seeder-416.notion.site/2241197c19ed800eab45c35073761c97?v=2241197c19ed8134b64f000cc26c5d31&p=2241197c19ed81399395fd66f73730af&pm=s)\n"
                            + "- 채팅방을 클릭했을 때 메시지를 조회합니다.\n"
                            + "\n**Path Variable:**\n"
                            + "- roomId (Long, required): 채팅방 ID\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CHAT_GET_HISTORY)
    @GetMapping("/rooms/{roomId}/messages")
    public BaseResponse<ChatResponseDTO.ChatHistoryResponseDTO> getChatHistory(
            @AuthenticationPrincipal PrincipalDetails pd, @PathVariable Long roomId) {
        Long memberId = pd.getMember().getId();
        ChatResponseDTO.ChatHistoryResponseDTO response = chatService.readHistory(roomId, memberId);
        return BaseResponse.onSuccess(SuccessStatus._OK, response);
    }

    @Operation(
            summary = "채팅방 나가기 API",
            description =
                    "# [v1.0 (2025-08-05)](https://clumsy-seeder-416.notion.site/2241197c19ed800eab45c35073761c97?v=2241197c19ed8134b64f000cc26c5d31&p=2371197c19ed8079a6e1c2331cb4f534&pm=s)\n"
                            + "- 채팅방을 나갑니다.\n"
                            + "- 참여자가 2명이면 채팅방이 살아있지만, 이미 한 명이 나갔다면 채팅방이 삭제됩니다.\n"
                            + "\n**Path Variable:**\n"
                            + "- roomId (Long, required): 채팅방 ID\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CHAT_LEAVE_ROOM)
    @DeleteMapping("/rooms/{roomId}/leave")
    public BaseResponse<ChatResponseDTO.LeaveChattingRoomResponseDTO> leaveChattingRoom(
            @AuthenticationPrincipal PrincipalDetails pd, @PathVariable Long roomId) {
        Long memberId = pd.getMember().getId();
        return BaseResponse.onSuccess(SuccessStatus._OK, chatService.leaveChattingRoom(roomId, memberId));
    }

    @Operation(
            summary = "상대방 차단 API",
            description =
                    "# [v1.0 (2025-09-25)](https://clumsy-seeder-416.notion.site/2db1197c19ed804ba3dbf57ba36860c4)\n"
                            + "- 상대방을 차단합니다.\n"
                            + "- 메시지를 주고받을 수 없습니다.\n"
                            + "\n**Request Body:**\n"
                            + "- opponentId (Long, required): 상대방 ID\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CHAT_BLOCK_MEMBER)
    @PostMapping("/block")
    public BaseResponse<BlockResponseDTO.BlockMemberDTO> block(
            @AuthenticationPrincipal PrincipalDetails pd, @RequestBody BlockRequestDTO.BlockMemberRequestDTO request) {
        Long memberId = pd.getMember().getId();
        return BaseResponse.onSuccess(SuccessStatus._OK, blockService.blockMember(memberId, request.opponentId()));
    }

    @Operation(
            summary = "상대방 차단 여부 확인 API",
            description =
                    "# [v1.0 (2025-09-25)](https://clumsy-seeder-416.notion.site/2db1197c19ed80769521eab9660ac53f)\n"
                            + "- 상대방을 차단했는지 검사합니다.\n"
                            + "\n**Path Variable:**\n"
                            + "- opponentId (Long, required): 상대방 ID\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CHAT_CHECK_BLOCK)
    @GetMapping("/check/block/{opponentId}")
    public BaseResponse<BlockResponseDTO.CheckBlockMemberDTO> checkBlock(
            @AuthenticationPrincipal PrincipalDetails pd, @PathVariable Long opponentId) {
        Long memberId = pd.getMember().getId();
        return BaseResponse.onSuccess(SuccessStatus._OK, blockService.checkBlock(memberId, opponentId));
    }

    @Operation(
            summary = "상대방 차단 해제 API",
            description =
                    "# [v1.0 (2025-09-25)](https://clumsy-seeder-416.notion.site/2db1197c19ed80b6a93fcbe277fc934c?pvs=74)\n"
                            + "- 상대방을 차단 해제합니다. 다시 메시지를 주고받을 수 있습니다.\n"
                            + "\n**Request Parameter:**\n"
                            + "- opponentId (Long, required): 상대방 ID\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CHAT_UNBLOCK_MEMBER)
    @DeleteMapping("/unblock")
    public BaseResponse<BlockResponseDTO.BlockMemberDTO> unblock(
            @AuthenticationPrincipal PrincipalDetails pd, @RequestParam Long opponentId) {
        Long memberId = pd.getMember().getId();
        return BaseResponse.onSuccess(SuccessStatus._OK, blockService.unblockMember(memberId, opponentId));
    }

    @Operation(
            summary = "차단한 대상 조회 API",
            description =
                    "# [v1.0 (2025-09-25)](https://clumsy-seeder-416.notion.site/2db1197c19ed8000b047d9857bcbbb2f)\n"
                            + "- 차단한 대상을 조회합니다.\n")
    @PreAuthorize("hasAnyRole('ADMIN', 'PARTNER')")
    @ApiErrorCodeExamples(SwaggerErrorCodes.CHAT_GET_BLOCK_LIST)
    @GetMapping("/block-list")
    public BaseResponse<List<BlockResponseDTO.BlockMemberDTO>> getBlockList(
            @AuthenticationPrincipal PrincipalDetails pd) {
        Long memberId = pd.getMember().getId();
        return BaseResponse.onSuccess(SuccessStatus._OK, blockService.getMyBlockList(memberId));
    }
}
