package com.gigstub.repository;

import com.gigstub.domain.entity.Ticket;
import com.gigstub.domain.enums.TicketStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    @Query("""
        SELECT t.seat.id FROM Ticket t
        WHERE t.event.id = :eventId AND t.status IN :statuses
        """)
    List<UUID> findSeatIdsByEventIdAndStatusIn(
            @Param("eventId") UUID eventId,
            @Param("statuses") Collection<TicketStatus> statuses);

    @Query("""
        SELECT t FROM Ticket t
        JOIN FETCH t.booking b
        JOIN FETCH t.event e
        JOIN FETCH t.seat s
        WHERE t.id = :ticketId
        """)
    Optional<Ticket> findDetailById(@Param("ticketId") UUID ticketId);

    long countByEventIdAndStatus(UUID eventId, TicketStatus status);

    long countByEventIdAndStatusIn(UUID eventId, Collection<TicketStatus> statuses);

    boolean existsByEventIdAndSeatIdAndStatusIn(
            UUID eventId,
            UUID seatId,
            Collection<TicketStatus> statuses);

    long countByStatus(TicketStatus status);

    @Query("""
        SELECT t.event.id, COUNT(t)
        FROM Ticket t
        WHERE t.event.id IN :eventIds AND t.status IN :statuses
        GROUP BY t.event.id
        """)
    List<Object[]> countActiveByEventIds(
            @Param("eventIds") Collection<UUID> eventIds,
            @Param("statuses") Collection<TicketStatus> statuses);

    @Query("""
        SELECT COALESCE(SUM(t.pricePaise), 0) FROM Ticket t
        WHERE t.event.id = :eventId AND t.status = :status
        """)
    long sumRevenuePaiseByEventIdAndStatus(
            @Param("eventId") UUID eventId,
            @Param("status") TicketStatus status);

    @Query("""
        SELECT t.event.id, COUNT(t), COALESCE(SUM(t.pricePaise), 0)
        FROM Ticket t
        WHERE t.status = :status
        GROUP BY t.event.id
        """)
    List<Object[]> aggregateConfirmedSalesByEvent(@Param("status") TicketStatus status);
}
