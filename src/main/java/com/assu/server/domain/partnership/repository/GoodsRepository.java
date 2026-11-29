package com.assu.server.domain.partnership.repository;

import com.assu.server.domain.partnership.entity.Goods;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoodsRepository extends JpaRepository<Goods, Long> {

    @Modifying
    @Query("delete from Goods g where g.content.id in :contentIds")
    void deleteAllByContentIds(@Param("contentIds") List<Long> contentIds);
}
