package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.backoffice.dto.BackofficeStoreSearchResponseDTO;
import com.assu.server.domain.backoffice.repository.BackofficeStoreRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BackofficeStoreServiceImpl implements BackofficeStoreService {

    private final BackofficeStoreRepository backofficeStoreRepository;

    @Override
    public List<BackofficeStoreSearchResponseDTO> searchActiveStores(String keyword) {
        return backofficeStoreRepository.searchActiveStores(toLikeKeyword(keyword));
    }

    private String toLikeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
