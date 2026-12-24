package com.example.mens_store.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import com.example.mens_store.entity.*;
import java.util.List;

public interface ItemJpaRepository extends JpaRepository<CatalogItem,Integer> {
    @EntityGraph(attributePaths="category")
    @Query("""
        select p from CatalogItem p join p.category c
        where (:admin=true or (p.active=true and c.active=true))
          and (:groupId is null or c.id=:groupId)
          and (:min is null or p.price>=:min) and (:max is null or p.price<=:max)
          and (:term='' or lower(p.name) like lower(concat('%',:term,'%')) escape '!'
               or lower(p.sku) like lower(concat('%',:term,'%')) escape '!')
        """)
    Page<CatalogItem> browse(boolean admin, Integer groupId, Long min, Long max, String term, Pageable pageable);

    @EntityGraph(attributePaths="category")
    List<CatalogItem> findTop4ByCategoryIdAndActiveTrueAndIdNotOrderByFeaturedDescIdDesc(Integer categoryId,Integer id);

    @Query(value="select count(*) from san_pham where trang_thai=1",nativeQuery=true)
    long activeCount();
}
