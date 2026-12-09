package com.gigstub.service;

import com.gigstub.config.GigStubProperties;
import com.gigstub.domain.entity.Event;
import com.gigstub.domain.entity.Seat;
import com.gigstub.domain.enums.EventStatus;
import com.gigstub.domain.enums.TicketStatus;
import com.gigstub.dto.booking.SeatHoldResponse;
import com.gigstub.exception.BadRequestException;
import com.gigstub.exception.ConflictException;
import com.gigstub.exception.ResourceNotFoundException;
import com.gigstub.repository.EventRepository;
import com.gigstub.repository.SeatRepository;
import com.gigstub.repository.TicketRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeatHoldService {

    private static final List<TicketStatus> ACTIVE_TICKET_STATUSES =
            List.of(TicketStatus.PENDING, TicketStatus.CONFIRMED);

    // Atomically checks NX availability, prunes expired entries from the user's event hold set,
    // enforces the per-user seat cap, acquires the seat hold with SET NX EX, and refreshes TTL
    // across all seats held by the same user for this event.
    private static final DefaultRedisScript<List> ACQUIRE_HOLD_SCRIPT = new DefaultRedisScript<>("""
            local holdKey = KEYS[1]
            local userSetKey = KEYS[2]
            local userId = ARGV[1]
            local seatId = ARGV[2]
            local ttl = tonumber(ARGV[3])
            local maxSeats = tonumber(ARGV[4])
            local keyPrefix = ARGV[5]

            local current = redis.call('GET', holdKey)
            if current and current ~= userId then
                return {'CONFLICT'}
            end

            local members = redis.call('SMEMBERS', userSetKey)
            local active = {}
            for _, m in ipairs(members) do
                local k = keyPrefix .. m
                local owner = redis.call('GET', k)
                if owner == userId then
                    table.insert(active, m)
                else
                    redis.call('SREM', userSetKey, m)
                end
            end

            if not current then
                if #active >= maxSeats then
                    return {'MAX_SEATS'}
                end
                local acquired = redis.call('SET', holdKey, userId, 'NX', 'EX', ttl)
                if not acquired then
                    return {'CONFLICT'}
                end
                redis.call('SADD', userSetKey, seatId)
                table.insert(active, seatId)
            end

            for _, m in ipairs(active) do
                redis.call('EXPIRE', keyPrefix .. m, ttl)
            end
            redis.call('EXPIRE', userSetKey, ttl)

            local result = {'OK'}
            for _, m in ipairs(active) do
                table.insert(result, m)
            end
            return result
            """, List.class);

    // Releases a single seat hold only if the caller currently owns it.
    private static final DefaultRedisScript<Long> RELEASE_HOLD_SCRIPT = new DefaultRedisScript<>("""
            local holdKey = KEYS[1]
            local userSetKey = KEYS[2]
            local userId = ARGV[1]
            local seatId = ARGV[2]

            local current = redis.call('GET', holdKey)
            if current == userId then
                redis.call('DEL', holdKey)
                redis.call('SREM', userSetKey, seatId)
                return 1
            end
            redis.call('SREM', userSetKey, seatId)
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;
    private final TicketRepository ticketRepository;
    private final RedisRateLimiterService rateLimiter;
    private final SeatEventBroadcaster broadcaster;
    private final GigStubProperties properties;

    public SeatHoldService(
            StringRedisTemplate redisTemplate,
            EventRepository eventRepository,
            SeatRepository seatRepository,
            TicketRepository ticketRepository,
            RedisRateLimiterService rateLimiter,
            SeatEventBroadcaster broadcaster,
            GigStubProperties properties) {
        this.redisTemplate = redisTemplate;
        this.eventRepository = eventRepository;
        this.seatRepository = seatRepository;
        this.ticketRepository = ticketRepository;
        this.rateLimiter = rateLimiter;
        this.broadcaster = broadcaster;
        this.properties = properties;
    }

    public static String holdKey(UUID eventId, UUID seatId) {
        return "hold:event:" + eventId + ":seat:" + seatId;
    }

    public static String holdKeyPrefix(UUID eventId) {
        return "hold:event:" + eventId + ":seat:";
    }

    public static String userSetKey(UUID userId, UUID eventId) {
        return "holds:user:" + userId + ":event:" + eventId;
    }

    @Transactional(readOnly = true)
    public SeatHoldResponse holdSeat(UUID eventId, UUID seatId, UUID userId) {
        rateLimiter.checkHoldLimit(userId);

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new BadRequestException("Event is not open for booking");
        }
        if (!Instant.now().isBefore(event.getEventDate())) {
            throw new BadRequestException("Event has already started");
        }

        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found"));
        if (!seat.getVenue().getId().equals(event.getVenue().getId())) {
            throw new BadRequestException("Seat does not belong to this event's venue");
        }

        if (ticketRepository.existsByEventIdAndSeatIdAndStatusIn(eventId, seatId, ACTIVE_TICKET_STATUSES)) {
            throw new ConflictException("SEAT_BOOKED", "Seat " + seat.getSeatCode() + " is already booked");
        }

        long ttlSeconds = properties.getBooking().getHoldTtlSeconds();
        int maxSeats = properties.getBooking().getMaxSeatsPerHold();

        @SuppressWarnings("unchecked")
        List<Object> scriptResult = redisTemplate.execute(
                ACQUIRE_HOLD_SCRIPT,
                List.of(holdKey(eventId, seatId), userSetKey(userId, eventId)),
                userId.toString(),
                seatId.toString(),
                String.valueOf(ttlSeconds),
                String.valueOf(maxSeats),
                holdKeyPrefix(eventId));

        if (scriptResult == null || scriptResult.isEmpty()) {
            throw new IllegalStateException("Redis hold script returned empty result");
        }

        String status = String.valueOf(scriptResult.get(0));
        if ("CONFLICT".equals(status)) {
            throw new ConflictException("SEAT_HELD", "Seat " + seat.getSeatCode() + " is currently held by another user");
        }
        if ("MAX_SEATS".equals(status)) {
            throw new BadRequestException("You can hold at most " + maxSeats + " seats per event");
        }

        List<UUID> heldIds = new ArrayList<>();
        for (int i = 1; i < scriptResult.size(); i++) {
            heldIds.add(UUID.fromString(String.valueOf(scriptResult.get(i))));
        }

        broadcaster.publish(eventId, List.of(seatId), "HELD");

        return new SeatHoldResponse(
                eventId,
                heldIds,
                ttlSeconds,
                Instant.now().plusSeconds(ttlSeconds));
    }

    public void releaseSeat(UUID eventId, UUID seatId, UUID userId) {
        Long released = redisTemplate.execute(
                RELEASE_HOLD_SCRIPT,
                List.of(holdKey(eventId, seatId), userSetKey(userId, eventId)),
                userId.toString(),
                seatId.toString());

        if (released != null && released > 0) {
            broadcaster.publish(eventId, List.of(seatId), "RELEASED");
        }
    }

    public void releaseSeatsOwnedByUser(UUID eventId, UUID userId, List<UUID> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            return;
        }
        List<UUID> released = new ArrayList<>();
        String userSet = userSetKey(userId, eventId);
        for (UUID seatId : seatIds) {
            Long count = redisTemplate.execute(
                    RELEASE_HOLD_SCRIPT,
                    List.of(holdKey(eventId, seatId), userSet),
                    userId.toString(),
                    seatId.toString());
            if (count != null && count > 0) {
                released.add(seatId);
            }
        }
        if (!released.isEmpty()) {
            broadcaster.publish(eventId, released, "RELEASED");
        }
    }

    public boolean verifyHoldsOwnedByUser(UUID eventId, UUID userId, List<UUID> seatIds) {
        List<String> keys = seatIds.stream().map(id -> holdKey(eventId, id)).toList();
        List<String> owners = redisTemplate.opsForValue().multiGet(keys);
        if (owners == null || owners.size() != seatIds.size()) {
            return false;
        }
        String expected = userId.toString();
        for (String owner : owners) {
            if (!expected.equals(owner)) {
                return false;
            }
        }
        return true;
    }

    public long getRemainingHoldTtlSeconds(UUID eventId, UUID seatId) {
        Long ttl = redisTemplate.getExpire(holdKey(eventId, seatId));
        return ttl != null && ttl > 0 ? ttl : 0L;
    }
}
