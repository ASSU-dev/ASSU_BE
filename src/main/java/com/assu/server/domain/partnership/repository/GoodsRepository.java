package com.assu.server.domain.partnership.repository;

import com.assu.server.domain.partnership.entity.Goods;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoodsRepository extends JpaRepository<Goods, Long> {

    @Modifying
    @Query("delete from Goods g where g.content.id in :contentIds")
    void deleteAllByContentIds(@Param("contentIds") List<Long> contentIds);

    @Modifying(flushAutomatically = true)
    @Query(
            "DELETE FROM Goods g WHERE g.content.id IN (SELECT pc.id FROM PaperContent pc WHERE pc.paper.id IN :paperIds)")
    void deleteAllByPaperIdIn(@Param("paperIds") Collection<Long> paperIds);
}
