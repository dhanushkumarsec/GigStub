package com.gigstub.repository;

import com.gigstub.domain.entity.EventPriceTier;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventPriceTierRepository extends JpaRepository<EventPriceTier, UUID> {
    List<EventPriceTier> findByEventId(UUID eventId);
}
