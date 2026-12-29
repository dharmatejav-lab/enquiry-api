package com.dharmalabs.enquiry.repository;

import com.dharmalabs.enquiry.domain.Enquiry;
import com.dharmalabs.enquiry.domain.EnquiryStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnquiryRepository extends JpaRepository<Enquiry, UUID> {

    Optional<Enquiry> findByIdempotencyKey(String idempotencyKey);

    Page<Enquiry> findByScoreGreaterThanEqual(int minScore, Pageable pageable);

    Page<Enquiry> findByStatusAndScoreGreaterThanEqual(EnquiryStatus status, int minScore, Pageable pageable);
}
