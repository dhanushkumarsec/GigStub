package com.gigstub.repository;

import com.gigstub.domain.entity.Booking;
import com.gigstub.domain.enums.BookingStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    @Query("""
        SELECT DISTINCT b FROM Booking b
        JOIN FETCH b.event e
        JOIN FETCH e.venue v
        LEFT JOIN FETCH b.tickets t
        LEFT JOIN FETCH t.seat s
        LEFT JOIN FETCH s.section
        WHERE b.user.id = :userId
        ORDER BY b.createdAt DESC
        """)
    List<Booking> findAllByUserIdWithDetails(@Param("userId") UUID userId);

    @Query("""
        SELECT DISTINCT b FROM Booking b
        JOIN FETCH b.event e
        JOIN FETCH e.venue v
        LEFT JOIN FETCH b.tickets t
        LEFT JOIN FETCH t.seat s
        LEFT JOIN FETCH s.section
        WHERE b.id = :bookingId
        """)
    Optional<Booking> findDetailById(@Param("bookingId") UUID bookingId);

    @Query("""
        SELECT b FROM Booking b
        WHERE b.status = :status AND b.expiresAt < :cutoff
        """)
    List<Booking> findExpiredPendingBookings(
            @Param("status") BookingStatus status,
            @Param("cutoff") Instant cutoff);
}
