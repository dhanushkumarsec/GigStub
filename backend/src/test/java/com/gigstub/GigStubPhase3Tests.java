package com.gigstub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gigstub.domain.entity.Booking;
import com.gigstub.domain.enums.BookingStatus;
import com.gigstub.domain.enums.PaymentStatus;
import com.gigstub.dto.auth.LoginRequest;
import com.gigstub.dto.auth.RegisterRequest;
import com.gigstub.dto.booking.CreateBookingRequest;
import com.gigstub.dto.booking.SeatHoldRequest;
import com.gigstub.repository.BookingRepository;
import com.gigstub.repository.PaymentRepository;
import com.gigstub.service.BookingReconciliationJob;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class GigStubPhase3Tests {

    private static final UUID EVENT_1_ID = UUID.fromString("33333333-3333-3333-3333-333333330001");
    private static final UUID EVENT_2_ID = UUID.fromString("33333333-3333-3333-3333-333333330002");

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
        registry.add("gigstub.rate-limit.hold-per-min", () -> 20);
        registry.add("gigstub.rate-limit.book-per-min", () -> 5);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private BookingReconciliationJob reconciliationJob;

    @Test
    void holdConfirmIdempotencyAndCancellationLifecycle() throws Exception {
        String user1Token = registerUser("u1-" + UUID.randomUUID() + "@gigstub.in");
        String user2Token = registerUser("u2-" + UUID.randomUUID() + "@gigstub.in");

        List<UUID> seatIds = fetchFreeSeatIds(EVENT_1_ID, 3);
        UUID seatA = seatIds.get(0);
        UUID seatB = seatIds.get(1);

        // User 1 holds seat A & seat B
        mockMvc.perform(post("/api/events/" + EVENT_1_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(seatA))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heldSeatIds", hasSize(1)));

        mockMvc.perform(post("/api/events/" + EVENT_1_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(seatB))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heldSeatIds", hasSize(2)));

        // User 2 cannot hold seat A
        mockMvc.perform(post("/api/events/" + EVENT_1_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(seatA))))
                .andExpect(status().isConflict());

        // Seat map reflects MINE for user1 and HELD for user2
        mockMvc.perform(get("/api/events/" + EVENT_1_ID + "/seats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myHeldSeatIds", hasSize(2)));

        // User 1 confirms booking with idempotency key
        String idemKey = "idem-" + UUID.randomUUID();
        CreateBookingRequest bookReq = new CreateBookingRequest(EVENT_1_ID, List.of(seatA, seatB), "tok_visa_4242");

        MvcResult bookRes1 = mockMvc.perform(post("/api/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user1Token)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("CONFIRMED")))
                .andExpect(jsonPath("$.paymentStatus", is("SUCCEEDED")))
                .andExpect(jsonPath("$.tickets", hasSize(2)))
                .andReturn();

        JsonNode bookingJson1 = objectMapper.readTree(bookRes1.getResponse().getContentAsString());
        String bookingId = bookingJson1.get("id").asText();
        String gatewayRef1 = bookingJson1.get("gatewayRef").asText();
        String ticketAId = bookingJson1.get("tickets").get(0).get("id").asText();

        // Retrying with the same Idempotency-Key returns the identical booking without double-charging
        MvcResult bookRes2 = mockMvc.perform(post("/api/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user1Token)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", is(bookingId)))
                .andExpect(jsonPath("$.gatewayRef", is(gatewayRef1)))
                .andReturn();
        assertThat(bookRes2.getResponse().getContentAsString()).isNotBlank();

        // Cancel one ticket (seat A or B) -> booking remains CONFIRMED, freed seat becomes re-bookable!
        MvcResult cancelTktRes = mockMvc.perform(post("/api/tickets/" + ticketAId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CONFIRMED")))
                .andReturn();

        UUID freedSeatId = UUID.fromString(
                objectMapper.readTree(cancelTktRes.getResponse().getContentAsString())
                        .get("tickets").get(0).get("seatId").asText());

        // User 2 can now hold and book that cancelled seat!
        mockMvc.perform(post("/api/events/" + EVENT_1_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(freedSeatId))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user2Token)
                        .header("Idempotency-Key", "idem-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateBookingRequest(EVENT_1_ID, List.of(freedSeatId), "tok_visa_4242"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("CONFIRMED")));

        // Cancel remaining booking -> payment becomes REFUNDED
        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELLED")))
                .andExpect(jsonPath("$.paymentStatus", is("REFUNDED")));
    }

    @Test
    void failedPaymentAndTimeoutReconciliationFreeSeats() throws Exception {
        String userToken = registerUser("reconcile-" + UUID.randomUUID() + "@gigstub.in");
        List<UUID> seatIds = fetchFreeSeatIds(EVENT_2_ID, 2);
        UUID seatFail = seatIds.get(0);
        UUID seatTimeout = seatIds.get(1);

        // 1. Payment failure frees the seat immediately
        mockMvc.perform(post("/api/events/" + EVENT_2_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(seatFail))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .header("Idempotency-Key", "fail-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateBookingRequest(EVENT_2_ID, List.of(seatFail), "tok_fail"))))
                .andExpect(status().isPaymentRequired());

        // Seat can be held again after failed payment
        mockMvc.perform(post("/api/events/" + EVENT_2_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(seatFail))))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/events/" + EVENT_2_ID + "/holds/" + seatFail)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isNoContent());

        // 2. Payment timeout creates PENDING booking; reconciliation job expires it and frees the seat
        mockMvc.perform(post("/api/events/" + EVENT_2_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(seatTimeout))))
                .andExpect(status().isOk());

        String timeoutKey = "timeout-" + UUID.randomUUID();
        mockMvc.perform(post("/api/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .header("Idempotency-Key", timeoutKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateBookingRequest(EVENT_2_ID, List.of(seatTimeout), "tok_timeout"))))
                .andExpect(status().isGatewayTimeout());

        Booking pending = bookingRepository.findAll().stream()
                .filter(b -> timeoutKey.equals(b.getIdempotencyKey()))
                .findFirst()
                .orElseThrow();
        assertThat(pending.getStatus()).isEqualTo(BookingStatus.PENDING);

        // Simulate expiry cutoff passed
        pending.setExpiresAt(Instant.now().minusSeconds(5));
        bookingRepository.saveAndFlush(pending);

        int reconciled = reconciliationJob.reconcileExpiredPendingBookings();
        assertThat(reconciled).isGreaterThanOrEqualTo(1);

        Booking expired = bookingRepository.findById(pending.getId()).orElseThrow();
        assertThat(expired.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(paymentRepository.findByBookingId(pending.getId()).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.FAILED);

        // Seat is free again
        mockMvc.perform(post("/api/events/" + EVENT_2_ID + "/holds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SeatHoldRequest(seatTimeout))))
                .andExpect(status().isOk());
    }

    @Test
    void rateLimiterEnforces429OnExcessiveBookingAttempts() throws Exception {
        String userToken = registerUser("ratelimit-" + UUID.randomUUID() + "@gigstub.in");
        List<UUID> seatIds = fetchFreeSeatIds(EVENT_2_ID, 1);
        UUID seatId = seatIds.get(0);

        // book-per-min is configured as 5 in this test class; 6th request without hold returns 429 before hold check
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/bookings")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                            .header("Idempotency-Key", "rl-" + i + "-" + UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new CreateBookingRequest(EVENT_2_ID, List.of(seatId), "tok_visa"))))
                    .andExpect(status().isConflict());
        }

        mockMvc.perform(post("/api/bookings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .header("Idempotency-Key", "rl-6-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateBookingRequest(EVENT_2_ID, List.of(seatId), "tok_visa"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    private String registerUser(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("Test Fan", email, "Pass@2026!"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private List<UUID> fetchFreeSeatIds(UUID eventId, int count) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/events/" + eventId + "/seats"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        List<UUID> freeIds = new ArrayList<>();
        for (JsonNode section : root.get("sections")) {
            for (JsonNode row : section.get("rows")) {
                for (JsonNode seat : row.get("seats")) {
                    if ("FREE".equals(seat.get("status").asText())) {
                        freeIds.add(UUID.fromString(seat.get("seatId").asText()));
                        if (freeIds.size() >= count) {
                            return freeIds;
                        }
                    }
                }
            }
        }
        throw new IllegalStateException("Not enough free seats");
    }
}
