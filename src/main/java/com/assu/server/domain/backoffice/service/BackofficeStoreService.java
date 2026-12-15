package com.assu.server.domain.backoffice.service;

import com.assu.server.domain.backoffice.dto.BackofficeStoreSearchResponseDTO;
import java.util.List;

public interface BackofficeStoreService {

    List<BackofficeStoreSearchResponseDTO> searchActiveStores(String keyword);
}
