package com.gigstub.repository;

import com.gigstub.domain.entity.Venue;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VenueRepository extends JpaRepository<Venue, UUID> {
    List<Venue> findAllByOrderByCityAscNameAsc();
}
