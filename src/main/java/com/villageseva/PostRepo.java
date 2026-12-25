package com.villageseva;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostRepo extends JpaRepository<ServicePost, String> {
    List<ServicePost> findByDeviceIdOrderByCreatedAtDesc(String deviceId);
    Optional<ServicePost> findByIdAndDeviceId(String id, String deviceId);
    long countByDeviceId(String deviceId);

    @Modifying
    @org.springframework.data.jpa.repository.Query("update ServicePost p set p.deviceId = :target where p.deviceId = :source")
    int reassignDeviceId(@Param("source") String source, @Param("target") String target);

    @Query("""
        select p from ServicePost p
        where (:availableOnly = false or p.available = true) and p.hidden = false
          and (:category is null or p.category = :category)
          and (:village is null or lower(p.village) like :village)
          and (:minPrice is null or p.price >= :minPrice)
          and (:maxPrice is null or p.price <= :maxPrice)
          and (:q is null or lower(p.title) like :q or lower(p.providerName) like :q or lower(p.village) like :q)
          and (p.lat is null or p.lng is null or
               (p.lat between :minLat and :maxLat and
                ((:wrapLng = false and p.lng between :minLng and :maxLng) or
                 (:wrapLng = true and (p.lng >= :minLng or p.lng <= :maxLng)))))
        """)
    List<ServicePost> search(@Param("category") String category, @Param("q") String q,
                             @Param("village") String village, @Param("minPrice") java.math.BigDecimal minPrice,
                             @Param("maxPrice") java.math.BigDecimal maxPrice, @Param("availableOnly") boolean availableOnly,
                             @Param("minLat") double minLat, @Param("maxLat") double maxLat,
                             @Param("minLng") double minLng, @Param("maxLng") double maxLng,
                             @Param("wrapLng") boolean wrapLng, Pageable page);
}
