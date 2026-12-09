package com.gigstub.repository;

import com.gigstub.domain.entity.Event;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    @Query("""
        SELECT DISTINCT e FROM Event e
        JOIN FETCH e.venue v
        LEFT JOIN FETCH e.priceTiers pt
        LEFT JOIN FETCH pt.section
        WHERE e.id = :id
        """)
    Optional<Event> findDetailById(@Param("id") UUID id);

    @Query("""
        SELECT DISTINCT e FROM Event e
        JOIN FETCH e.venue v
        LEFT JOIN FETCH e.priceTiers pt
        LEFT JOIN FETCH pt.section
        WHERE e.slug = :slug
        """)
    Optional<Event> findDetailBySlug(@Param("slug") String slug);

    boolean existsBySlug(String slug);
}
