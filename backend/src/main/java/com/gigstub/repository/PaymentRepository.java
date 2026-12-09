package com.gigstub.repository;

import com.gigstub.domain.entity.Payment;
import com.gigstub.domain.enums.PaymentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    Optional<Payment> findByBookingId(UUID bookingId);
    List<Payment> findByStatusAndUpdatedAtBefore(PaymentStatus status, Instant cutoff);
}
