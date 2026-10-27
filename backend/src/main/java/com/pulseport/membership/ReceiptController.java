package com.pulseport.membership;

import com.pulseport.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Payment receipts of memberships (D70): PDF, and a 5-minute link that opens it without signing in. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Validated
@Tag(name = "Receipts", description = "Payment receipts of memberships (not GST invoices)")
public class ReceiptController {

    private static final String LANG = "^(en|hi)$";
    private static final String LANG_MESSAGE = "lang must be en or hi";

    private final ReceiptService receiptService;

    @GetMapping("/manage/memberships/{id}/receipt")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Receipt PDF of a membership payment",
            description = "D70. lang en (default) or hi. 404 out of scope, or when the membership has no recorded payment.")
    public ResponseEntity<byte[]> staffPdf(@PathVariable Long id,
                                           @RequestParam(defaultValue = "en") @Pattern(regexp = LANG, message = LANG_MESSAGE) String lang) {
        return pdf(receiptService.forStaff(id, lang));
    }

    @PostMapping("/manage/memberships/{id}/receipt-link")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Signed link to the receipt PDF",
            description = "D70. data {url, expiresAt}: the url opens the PDF without a bearer token for 5 minutes (browser, "
                    + "app viewer, WhatsApp share). Same scope and 404s as the PDF.")
    public ApiResponse<ReceiptService.Link> staffLink(@PathVariable Long id,
                                                      @RequestParam(defaultValue = "en") @Pattern(regexp = LANG, message = LANG_MESSAGE) String lang) {
        return ApiResponse.success(receiptService.staffLink(id, lang));
    }

    @GetMapping("/me/memberships/{id}/receipt")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Receipt PDF of my membership payment", description = "D70. Own memberships only (else 404).")
    public ResponseEntity<byte[]> memberPdf(@PathVariable Long id,
                                            @RequestParam(defaultValue = "en") @Pattern(regexp = LANG, message = LANG_MESSAGE) String lang) {
        return pdf(receiptService.forMember(id, lang));
    }

    @PostMapping("/me/memberships/{id}/receipt-link")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Signed link to my receipt PDF", description = "D70. As the staff link, own memberships only.")
    public ApiResponse<ReceiptService.Link> memberLink(@PathVariable Long id,
                                                       @RequestParam(defaultValue = "en") @Pattern(regexp = LANG, message = LANG_MESSAGE) String lang) {
        return ApiResponse.success(receiptService.memberLink(id, lang));
    }

    @GetMapping("/public/receipts/{token}")
    @Operation(summary = "Receipt PDF by signed link",
            description = "D70. No sign-in. 404 for an expired, altered or unknown link. Not cached.")
    public ResponseEntity<byte[]> byLink(@PathVariable String token) {
        return pdf(receiptService.bySignedToken(token));
    }

    private static ResponseEntity<byte[]> pdf(ReceiptService.Pdf pdf) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("receipt-" + pdf.receiptNo() + ".pdf").build().toString())
                .body(pdf.content());
    }
}
