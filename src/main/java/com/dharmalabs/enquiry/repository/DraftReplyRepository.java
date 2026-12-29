package com.dharmalabs.enquiry.repository;

import com.dharmalabs.enquiry.domain.DraftReply;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DraftReplyRepository extends JpaRepository<DraftReply, UUID> {

    List<DraftReply> findByEnquiryIdOrderByCreatedAtAsc(UUID enquiryId);
}
