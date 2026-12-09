package com.gigstub.repository;

import com.gigstub.domain.entity.VenueSection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VenueSectionRepository extends JpaRepository<VenueSection, UUID> {
    List<VenueSection> findByVenueIdOrderByDisplayOrderAsc(UUID venueId);
}
