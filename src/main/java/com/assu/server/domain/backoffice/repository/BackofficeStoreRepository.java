package com.assu.server.domain.backoffice.repository;

import com.assu.server.domain.backoffice.dto.BackofficeStoreSearchResponseDTO;
import com.assu.server.domain.store.entity.Store;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface BackofficeStoreRepository extends Repository<Store, Long> {

    @Query("""
            SELECT new com.assu.server.domain.backoffice.dto.BackofficeStoreSearchResponseDTO(
                st.id,
                st.name,
                st.partner.id,
                st.address,
                CASE WHEN EXISTS (
                    SELECT 1 FROM Paper pa
                    WHERE pa.store = st
                      AND pa.isActivated = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
                ) THEN true ELSE false END)
            FROM Store st
            WHERE st.isActivate = com.assu.server.domain.common.enums.ActivationStatus.ACTIVE
              AND (:keyword IS NULL OR st.name LIKE CONCAT('%', :keyword, '%') ESCAPE '!')
            ORDER BY st.name ASC, st.id ASC
            """)
    List<BackofficeStoreSearchResponseDTO> searchActiveStores(@Param("keyword") String keyword);
}
