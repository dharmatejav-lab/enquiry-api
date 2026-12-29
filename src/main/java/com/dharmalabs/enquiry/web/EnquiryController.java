package com.dharmalabs.enquiry.web;

import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.service.CreateResult;
import com.dharmalabs.enquiry.service.EnquiryService;
import com.dharmalabs.enquiry.web.dto.ChangeStatusRequest;
import com.dharmalabs.enquiry.web.dto.CreateEnquiryRequest;
import com.dharmalabs.enquiry.web.dto.CreatedEnquiryResponse;
import com.dharmalabs.enquiry.web.dto.DraftReplyResponse;
import com.dharmalabs.enquiry.web.dto.EnquiryResponse;
import com.dharmalabs.enquiry.web.dto.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/enquiries")
public class EnquiryController {

    private final EnquiryService service;

    public EnquiryController(EnquiryService service) {
        this.service = service;
    }

    /**
     * 201 for a new enquiry, 200 when the same Idempotency-Key and body are sent again. This is the one public
     * endpoint under /api, so it answers with a receipt and not the enquiry.
     */
    @PostMapping
    public ResponseEntity<CreatedEnquiryResponse> create(
            @RequestHeader(name = "Idempotency-Key", required = false)
            @Pattern(regexp = "[\\x21-\\x7E]{1,100}", message = "must be 1-100 visible characters with no spaces")
            String idempotencyKey,
            @Valid @RequestBody CreateEnquiryRequest request) {
        CreateResult result = service.create(request, idempotencyKey);
        UUID id = result.enquiry().id();
        CreatedEnquiryResponse receipt = CreatedEnquiryResponse.received(id);
        if (!result.created()) {
            return ResponseEntity.ok(receipt);
        }
        return ResponseEntity.created(URI.create("/api/v1/enquiries/" + id)).body(receipt);
    }

    @GetMapping
    public PageResponse<EnquiryResponse> list(
            @RequestParam(required = false) EnquiryStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100) int minScore,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, minScore, page, size);
    }

    @GetMapping("/{id}")
    public EnquiryResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PatchMapping("/{id}/status")
    public EnquiryResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody ChangeStatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @PostMapping("/{id}/draft-reply")
    @ResponseStatus(HttpStatus.CREATED)
    public DraftReplyResponse createDraft(@PathVariable UUID id) {
        return service.createDraft(id);
    }

    @GetMapping("/{id}/drafts")
    public List<DraftReplyResponse> listDrafts(@PathVariable UUID id) {
        return service.listDrafts(id);
    }
}
