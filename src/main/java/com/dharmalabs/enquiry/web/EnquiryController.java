package com.dharmalabs.enquiry.web;

import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.service.CreateResult;
import com.dharmalabs.enquiry.service.EnquiryService;
import com.dharmalabs.enquiry.web.dto.ApproveDraftRequest;
import com.dharmalabs.enquiry.web.dto.ChangeStatusRequest;
import com.dharmalabs.enquiry.web.dto.CreateEnquiryRequest;
import com.dharmalabs.enquiry.web.dto.CreatedEnquiryResponse;
import com.dharmalabs.enquiry.web.dto.DraftReplyResponse;
import com.dharmalabs.enquiry.web.dto.EditDraftRequest;
import com.dharmalabs.enquiry.web.dto.EnquiryResponse;
import com.dharmalabs.enquiry.web.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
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
import org.springframework.web.bind.annotation.PutMapping;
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
    @Operation(summary = "Submit an enquiry (public, rate limited)")
    @SecurityRequirements
    @ApiResponse(responseCode = "201", description = "Received", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Already received with this Idempotency-Key", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "409", description = "Idempotency-Key already used for a different enquiry", content = @Content)
    @ApiResponse(responseCode = "429", description = "Too many requests; see Retry-After", content = @Content)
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

    @Operation(summary = "List enquiries, newest first")
    @ApiResponse(responseCode = "200", description = "A page of enquiries", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "401", description = "Missing or wrong API key", content = @Content)
    @GetMapping
    public PageResponse<EnquiryResponse> list(
            @RequestParam(required = false) EnquiryStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100) int minScore,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, minScore, page, size);
    }

    @Operation(summary = "Get one enquiry with its score breakdown")
    @ApiResponse(responseCode = "200", description = "The enquiry", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "401", description = "Missing or wrong API key", content = @Content)
    @ApiResponse(responseCode = "404", description = "No such enquiry", content = @Content)
    @GetMapping("/{id}")
    public EnquiryResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @Operation(summary = "Move an enquiry to its next status")
    @ApiResponse(responseCode = "200", description = "The updated enquiry", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "401", description = "Missing or wrong API key", content = @Content)
    @ApiResponse(responseCode = "404", description = "No such enquiry", content = @Content)
    @ApiResponse(responseCode = "409", description = "That move is not allowed, or the enquiry changed meanwhile", content = @Content)
    @PatchMapping("/{id}/status")
    public EnquiryResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody ChangeStatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @Operation(summary = "Write and store a draft reply. Sends nothing")
    @ApiResponse(responseCode = "201", description = "The new draft", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "401", description = "Missing or wrong API key", content = @Content)
    @ApiResponse(responseCode = "404", description = "No such enquiry", content = @Content)
    @ApiResponse(responseCode = "409", description = "The enquiry is not ready for a draft", content = @Content)
    @PostMapping("/{id}/draft-reply")
    @ResponseStatus(HttpStatus.CREATED)
    public DraftReplyResponse createDraft(@PathVariable UUID id) {
        return service.createDraft(id);
    }

    @Operation(summary = "List the drafts for an enquiry, oldest first")
    @ApiResponse(responseCode = "200", description = "The drafts", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "401", description = "Missing or wrong API key", content = @Content)
    @ApiResponse(responseCode = "404", description = "No such enquiry", content = @Content)
    @GetMapping("/{id}/drafts")
    public List<DraftReplyResponse> listDrafts(@PathVariable UUID id) {
        return service.listDrafts(id);
    }

    @Operation(summary = "Edit a draft. Editing an approved draft removes the approval")
    @ApiResponse(responseCode = "200", description = "The updated draft", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "401", description = "Missing or wrong API key", content = @Content)
    @ApiResponse(responseCode = "404", description = "No such enquiry or draft", content = @Content)
    @ApiResponse(responseCode = "409", description = "Stale version, or the enquiry is closed or spam", content = @Content)
    @PutMapping("/{id}/drafts/{draftId}")
    public DraftReplyResponse editDraft(@PathVariable UUID id, @PathVariable UUID draftId,
                                        @Valid @RequestBody EditDraftRequest request) {
        return service.editDraft(id, draftId, request.body(), request.version());
    }

    @Operation(summary = "Approve a draft. Sends nothing")
    @ApiResponse(responseCode = "200", description = "The approved draft", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    @ApiResponse(responseCode = "401", description = "Missing or wrong API key", content = @Content)
    @ApiResponse(responseCode = "404", description = "No such enquiry or draft", content = @Content)
    @ApiResponse(responseCode = "409", description = "Stale version, or the enquiry is closed or spam", content = @Content)
    @PostMapping("/{id}/drafts/{draftId}/approve")
    public DraftReplyResponse approveDraft(@PathVariable UUID id, @PathVariable UUID draftId,
                                           @Valid @RequestBody ApproveDraftRequest request) {
        return service.approveDraft(id, draftId, request.version());
    }
}
