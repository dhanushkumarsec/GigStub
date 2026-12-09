package com.gigstub;

import static org.assertj.core.api.Assertions.assertThat;

import com.gigstub.domain.entity.User;
import com.gigstub.domain.enums.TicketStatus;
import com.gigstub.domain.enums.UserRole;
import com.gigstub.dto.booking.BookingResponse;
import com.gigstub.dto.booking.CreateBookingRequest;
import com.gigstub.dto.booking.SeatMapResponse;
import com.gigstub.exception.ConflictException;
import com.gigstub.repository.TicketRepository;
import com.gigstub.repository.UserRepository;
import com.gigstub.service.BookingService;
import com.gigstub.service.SeatHoldService;
import com.gigstub.service.SeatMapService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class SeatBookingConcurrencyTest {

    private static final UUID EVENT_1_ID = UUID.fromString("33333333-3333-3333-3333-333333330001");
    private static final UUID EVENT_3_ID = UUID.fromString("33333333-3333-3333-3333-333333330003");
    private static final int THREAD_COUNT = 100;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("gigstub")
            .withUsername("gigstub")
            .withPassword("gigstub");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // Allow high concurrency from single-user DB-layer safety-net stress test below.
        registry.add("gigstub.rate-limit.hold-per-min", () -> 500);
        registry.add("gigstub.rate-limit.book-per-min", () -> 500);
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private SeatMapService seatMapService;

    @Autowired
    private SeatHoldService seatHoldService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void hundredThreadsRacingToHoldAndBookSameSeatYieldsExactlyOneWinner() throws Exception {
        UUID targetSeatId = findFirstFreeSeatId(EVENT_1_ID);

        List<UUID> userIds = new ArrayList<>(THREAD_COUNT);
        String encodedPw = passwordEncoder.encode("Pass@2026!");
        for (int i = 0; i < THREAD_COUNT; i++) {
            User user = new User();
            user.setEmail("racer-" + i + "-" + UUID.randomUUID().toString().substring(0, 6) + "@gigstub.in");
            user.setFullName("Racer " + i);
            user.setPasswordHash(encodedPw);
            user.setRole(UserRole.USER);
            userIds.add(userRepository.save(user).getId());
        }

        CountDownLatch readyLatch = new CountDownLatch(THREAD_COUNT);
        CountDownLatch startGun = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger unexpectedErrors = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(THREAD_COUNT)) {
            for (int i = 0; i < THREAD_COUNT; i++) {
                final UUID userId = userIds.get(i);
                pool.submit(() -> {
                    readyLatch.countDown();
                    try {
                        startGun.await();
                        seatHoldService.holdSeat(EVENT_1_ID, targetSeatId, userId);
                        BookingResponse response = bookingService.confirmBooking(
                                userId,
                                "race-" + userId + "-" + targetSeatId,
                                new CreateBookingRequest(EVENT_1_ID, List.of(targetSeatId), "tok_visa_4242"));
                        assertThat(response.tickets()).hasSize(1);
                        successes.incrementAndGet();
                    } catch (ConflictException ex) {
                        conflicts.incrementAndGet();
                    } catch (Throwable ex) {
                        unexpectedErrors.incrementAndGet();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            assertThat(readyLatch.await(15, TimeUnit.SECONDS)).isTrue();
            startGun.countDown();
            assertThat(doneLatch.await(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(unexpectedErrors.get()).isZero();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(THREAD_COUNT - 1);

        long confirmedCount = ticketRepository.findAll().stream()
                .filter(t -> t.getEvent().getId().equals(EVENT_1_ID)
                        && t.getSeat().getId().equals(targetSeatId)
                        && t.getStatus() == TicketStatus.CONFIRMED)
                .count();
        assertThat(confirmedCount).isEqualTo(1L);
    }

    @Test
    void hundredConcurrentConfirmRequestsBySameHoldOwnerStillYieldExactlyOneBookingViaDbUniqueIndex()
            throws Exception {
        UUID targetSeatId = findFirstFreeSeatId(EVENT_3_ID);

        User singleOwner = new User();
        singleOwner.setEmail("owner-" + UUID.randomUUID().toString().substring(0, 6) + "@gigstub.in");
        singleOwner.setFullName("Hold Owner");
        singleOwner.setPasswordHash(passwordEncoder.encode("Pass@2026!"));
        singleOwner.setRole(UserRole.USER);
        UUID ownerId = userRepository.save(singleOwner).getId();

        // Same user holds the seat once, then 100 threads fire distinct Idempotency-Keys at confirmBooking.
        // All 100 pass the Redis ownership check simultaneously; PostgreSQL uq_tickets_active_event_seat
        // must guarantee exactly 1 booking succeeds.
        seatHoldService.holdSeat(EVENT_3_ID, targetSeatId, ownerId);

        CountDownLatch readyLatch = new CountDownLatch(THREAD_COUNT);
        CountDownLatch startGun = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger unexpectedErrors = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(THREAD_COUNT)) {
            for (int i = 0; i < THREAD_COUNT; i++) {
                final String idemKey = "db-race-" + i + "-" + UUID.randomUUID();
                pool.submit(() -> {
                    readyLatch.countDown();
                    try {
                        startGun.await();
                        bookingService.confirmBooking(
                                ownerId,
                                idemKey,
                                new CreateBookingRequest(EVENT_3_ID, List.of(targetSeatId), "tok_visa_4242"));
                        successes.incrementAndGet();
                    } catch (ConflictException ex) {
                        conflicts.incrementAndGet();
                    } catch (Throwable ex) {
                        unexpectedErrors.incrementAndGet();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            assertThat(readyLatch.await(15, TimeUnit.SECONDS)).isTrue();
            startGun.countDown();
            assertThat(doneLatch.await(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(unexpectedErrors.get()).isZero();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(THREAD_COUNT - 1);
    }

    private UUID findFirstFreeSeatId(UUID eventId) {
        SeatMapResponse map = seatMapService.getSeatMap(eventId, null);
        return map.sections().stream()
                .flatMap(sec -> sec.rows().stream())
                .flatMap(row -> row.seats().stream())
                .filter(s -> s.status() == SeatMapResponse.SeatAvailability.FREE)
                .map(SeatMapResponse.SeatNodeDto::seatId)
                .findFirst()
                .orElseThrow();
    }
}
