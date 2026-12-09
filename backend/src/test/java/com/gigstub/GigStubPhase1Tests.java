package com.gigstub;

import static org.assertj.core.api.Assertions.assertThat;

import com.gigstub.domain.entity.User;
import com.gigstub.domain.entity.Venue;
import com.gigstub.domain.enums.UserRole;
import com.gigstub.repository.EventPriceTierRepository;
import com.gigstub.repository.EventRepository;
import com.gigstub.repository.SeatRepository;
import com.gigstub.repository.UserRepository;
import com.gigstub.repository.VenueRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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
class GigStubPhase1Tests {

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
    private UserRepository userRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private EventPriceTierRepository priceTierRepository;

    @Test
    void schemaAndSeedDataValidateCleanly() {
        assertThat(userRepository.count()).isEqualTo(2);
        User admin = userRepository.findByEmailIgnoreCase("admin@gigstub.in").orElseThrow();
        User fan = userRepository.findByEmailIgnoreCase("fan@gigstub.in").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(fan.getRole()).isEqualTo(UserRole.USER);

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertThat(encoder.matches("Admin@GigStub2026!", admin.getPasswordHash())).isTrue();
        assertThat(encoder.matches("Fan@GigStub2026!", fan.getPasswordHash())).isTrue();

        List<Venue> venues = venueRepository.findAllByOrderByCityAscNameAsc();
        assertThat(venues).hasSize(6);
        assertThat(venues).extracting(Venue::getCity)
                .containsExactlyInAnyOrder("Bengaluru", "Bengaluru", "Chennai", "Chennai", "Hyderabad", "Hyderabad");

        for (Venue venue : venues) {
            assertThat(seatRepository.findAllByVenueIdWithSection(venue.getId())).hasSize(venue.getCapacity());
        }

        assertThat(eventRepository.count()).isEqualTo(10);
        assertThat(priceTierRepository.count()).isEqualTo(30);
    }
}
