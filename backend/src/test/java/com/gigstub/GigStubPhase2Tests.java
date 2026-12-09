package com.gigstub;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gigstub.domain.enums.EventStatus;
import com.gigstub.dto.admin.CreateEventRequest;
import com.gigstub.dto.admin.CreateVenueRequest;
import com.gigstub.dto.admin.UpdateEventStatusRequest;
import com.gigstub.dto.auth.LoginRequest;
import com.gigstub.dto.auth.RegisterRequest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
class GigStubPhase2Tests {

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
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registerLoginAndProfileFlow() throws Exception {
        String email = "listener-" + UUID.randomUUID().toString().substring(0, 8) + "@gigstub.in";
        RegisterRequest reg = new RegisterRequest("Vikram Menon", email, "StrongPass#2026");

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.email", is(email)))
                .andExpect(jsonPath("$.user.role", is("USER")))
                .andReturn();

        String token = objectMapper.readTree(regResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        // Duplicate email returns 409
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isConflict());

        // Me endpoint requires valid token
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is(email)))
                .andExpect(jsonPath("$.fullName", is("Vikram Menon")));

        // Login with bad password returns 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "WrongPassword"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void publicEventFilteringSearchPaginationAndDetail() throws Exception {
        mockMvc.perform(get("/api/events").param("page", "0").param("size", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(4)))
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(10)))
                .andExpect(jsonPath("$.hasNext", is(true)));

        mockMvc.perform(get("/api/events").param("city", "chennai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)));

        mockMvc.perform(get("/api/events").param("q", "Thaikkudam"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].city", is("Bengaluru")));

        mockMvc.perform(get("/api/events/agam-aching-for-the-sun-chennai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.venue.name", is("The Music Academy — TTK Auditorium")))
                .andExpect(jsonPath("$.priceTiers", hasSize(3)));

        mockMvc.perform(get("/api/events/non-existent-slug"))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminRbacAndVenueEventCreationFlow() throws Exception {
        String fanToken = loginAndGetToken("fan@gigstub.in", "Fan@GigStub2026!");
        String adminToken = loginAndGetToken("admin@gigstub.in", "Admin@GigStub2026!");

        // Regular USER is forbidden on /api/admin/**
        mockMvc.perform(get("/api/admin/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fanToken))
                .andExpect(status().isForbidden());

        // Admin creates a venue with 2 sections and 14 seats
        CreateVenueRequest venueReq = new CreateVenueRequest(
                "CounterCulture Basement",
                "Bengaluru",
                "Whitefield Main Rd, Bengaluru",
                List.of(
                        new CreateVenueRequest.SectionLayoutRequest(
                                "Stage Front", "FRT",
                                List.of(new CreateVenueRequest.RowLayoutRequest("A", 6))),
                        new CreateVenueRequest.SectionLayoutRequest(
                                "Bar Deck", "BAR",
                                List.of(new CreateVenueRequest.RowLayoutRequest("B", 8)))));

        MvcResult venueRes = mockMvc.perform(post("/api/admin/venues")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(venueReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capacity", is(14)))
                .andExpect(jsonPath("$.sections", hasSize(2)))
                .andReturn();

        JsonNode venueJson = objectMapper.readTree(venueRes.getResponse().getContentAsString());
        UUID venueId = UUID.fromString(venueJson.get("id").asText());
        UUID sec1Id = UUID.fromString(venueJson.get("sections").get(0).get("id").asText());
        UUID sec2Id = UUID.fromString(venueJson.get("sections").get(1).get("id").asText());

        Instant eventDate = Instant.now().plus(30, ChronoUnit.DAYS);
        Instant doorsOpen = eventDate.minus(90, ChronoUnit.MINUTES);

        CreateEventRequest eventReq = new CreateEventRequest(
                venueId,
                "Peter Cat Recording Co. — Late Shift",
                "Peter Cat Recording Co. + Begum",
                "Jazz Cabaret Indie",
                "Intimate basement set in Whitefield.",
                "LIMITED RUN",
                eventDate,
                doorsOpen,
                EventStatus.DRAFT,
                List.of(
                        new CreateEventRequest.PriceTierInput(sec1Id, "Stage Front", 229900),
                        new CreateEventRequest.PriceTierInput(sec2Id, "Bar Deck", 149900)));

        MvcResult eventRes = mockMvc.perform(post("/api/admin/events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(eventReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("DRAFT")))
                .andExpect(jsonPath("$.totalCapacity", is(14)))
                .andReturn();

        String createdEventId = objectMapper.readTree(eventRes.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(patch("/api/admin/events/" + createdEventId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateEventStatusRequest(EventStatus.PUBLISHED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PUBLISHED")));

        mockMvc.perform(get("/api/admin/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents", greaterThanOrEqualTo(11)));
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
