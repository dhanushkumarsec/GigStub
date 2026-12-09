package com.gigstub.repository;

import com.gigstub.domain.entity.Seat;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatRepository extends JpaRepository<Seat, UUID> {

    @Query("""
        SELECT s FROM Seat s
        JOIN FETCH s.section sec
        WHERE s.venue.id = :venueId
        ORDER BY sec.displayOrder ASC, s.rowLabel ASC, s.seatNumber ASC
        """)
    List<Seat> findAllByVenueIdWithSection(@Param("venueId") UUID venueId);

    List<Seat> findByVenueIdAndIdIn(UUID venueId, List<UUID> ids);
}
