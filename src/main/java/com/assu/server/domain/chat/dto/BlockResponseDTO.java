package com.assu.server.domain.chat.dto;

import com.assu.server.domain.chat.entity.Block;
import com.assu.server.domain.member.entity.Member;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class BlockResponseDTO {

    public record BlockMemberDTO(Long memberId, String name, LocalDateTime blockDate) {
        public static BlockMemberDTO of(Long blockedId, String blockedName) {
            return new BlockMemberDTO(blockedId, blockedName, LocalDateTime.now());
        }

        public static BlockMemberDTO from(Block block, Map<Long, String> nameByMemberId) {
            Member blockedMember = block.getBlocked();
            if (blockedMember == null) {
                return new BlockMemberDTO(null, null, block.getCreatedAt());
            }
            return new BlockMemberDTO(
                    blockedMember.getId(), nameByMemberId.get(blockedMember.getId()), block.getCreatedAt());
        }

        public static List<BlockMemberDTO> fromList(List<Block> blockList, Map<Long, String> nameByMemberId) {
            return blockList.stream()
                    .map(block -> BlockMemberDTO.from(block, nameByMemberId))
                    .collect(Collectors.toList());
        }
    }

    public record CheckBlockMemberDTO(Long memberId, String name, boolean blocked) {
        public static CheckBlockMemberDTO of(Long blockedId, String blockedName, boolean blocked) {
            return new CheckBlockMemberDTO(blockedId, blockedName, blocked);
        }
    }
}
