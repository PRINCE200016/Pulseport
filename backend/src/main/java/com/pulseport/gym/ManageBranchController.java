package com.pulseport.gym;

import com.pulseport.common.PublicUrls;
import com.pulseport.platform.PlanFeature;
import com.pulseport.report.PosterContent;
import com.pulseport.report.QrCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Branch QR downloads shared by the Gym Owner (any branch of the gym) and the Branch Admin (own
 * branch only; any other id is 404). The QR is fixed for the life of the branch (BR-02) and opens
 * the member registration page.
 */
@RestController
@RequestMapping("/api/v1/manage/branches")
@RequiredArgsConstructor
@Tag(name = "Manage - branches", description = "Branch QR code and printable poster (Gym Owner and Branch Admin)")
public class ManageBranchController {

    private final BranchService branchService;
    private final QrCodeService qrCodeService;
    private final PublicUrls publicUrls;
    private final GymRepository gymRepository;
    private final PlanFeatureGuard planFeatureGuard;

    @GetMapping("/{id}/qr")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Branch QR code (PNG)",
            description = "Encodes the fixed member registration link of the branch. A Branch Admin can only get their own branch.")
    public ResponseEntity<byte[]> qr(@PathVariable Long id) {
        Branch branch = branchService.scopedBranch(id);
        return file(qrCodeService.png(publicUrls.branchJoin(branch.getMemberQrToken()), QrCodeService.DEFAULT_PNG_SIZE),
                MediaType.IMAGE_PNG, "pulseport-" + fileCode(branch) + "-qr.png");
    }

    @GetMapping("/{id}/qr-poster")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Printable branch QR poster (PDF)",
            description = "A4 poster with the gym and branch name, the QR code and bilingual instructions (D20).")
    public ResponseEntity<byte[]> poster(@PathVariable Long id) {
        Branch branch = branchService.scopedBranch(id);
        String gymName = gymRepository.findById(branch.getGymId()).map(Gym::getName).orElse("");
        byte[] pdf = qrCodeService.poster(new PosterContent(
                "Scan to join",
                "जुड़ने के लिए स्कैन करें",
                gymName + " · " + branch.getName(),
                publicUrls.branchJoin(branch.getMemberQrToken()),
                List.of("Open your phone camera / अपने फ़ोन का कैमरा खोलें",
                        "Scan the QR code / QR कोड स्कैन करें",
                        "Fill the form and wait for approval / फ़ॉर्म भरें और मंज़ूरी का इंतज़ार करें")));
        return file(pdf, MediaType.APPLICATION_PDF, "pulseport-" + fileCode(branch) + "-poster.pdf");
    }

    @GetMapping("/{id}/checkin-qr")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Branch check-in QR code (PNG)",
            description = "Members scan it to check themselves in (M7.3); separate from the join QR. Needs SELF_CHECK_IN on the plan "
                    + "(else 403 FEATURE_NOT_IN_PLAN). A Branch Admin can only get their own branch.")
    public ResponseEntity<byte[]> checkInQr(@PathVariable Long id) {
        Branch branch = branchService.scopedBranch(id);
        planFeatureGuard.require(branch.getGymId(), PlanFeature.SELF_CHECK_IN);
        return file(qrCodeService.png(publicUrls.checkIn(branch.getCheckinToken()), QrCodeService.DEFAULT_PNG_SIZE),
                MediaType.IMAGE_PNG, "pulseport-" + fileCode(branch) + "-check-in-qr.png");
    }

    @GetMapping("/{id}/checkin-poster")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Printable check-in QR poster (PDF)",
            description = "A4 poster for the entrance: members scan it to check in (M7.3, bilingual). Needs SELF_CHECK_IN.")
    public ResponseEntity<byte[]> checkInPoster(@PathVariable Long id) {
        Branch branch = branchService.scopedBranch(id);
        planFeatureGuard.require(branch.getGymId(), PlanFeature.SELF_CHECK_IN);
        String gymName = gymRepository.findById(branch.getGymId()).map(Gym::getName).orElse("");
        byte[] pdf = qrCodeService.poster(new PosterContent(
                "Scan to check in",
                "चेक-इन के लिए स्कैन करें",
                gymName + " · " + branch.getName(),
                publicUrls.checkIn(branch.getCheckinToken()),
                List.of("Open your phone camera / अपने फ़ोन का कैमरा खोलें",
                        "Scan the QR code / QR कोड स्कैन करें",
                        "Sign in to PulsePort, you are checked in / PulsePort में साइन इन करें, आपका चेक-इन हो गया")));
        return file(pdf, MediaType.APPLICATION_PDF, "pulseport-" + fileCode(branch) + "-check-in-poster.pdf");
    }

    private static String fileCode(Branch branch) {
        return branch.getBranchCode() != null ? branch.getBranchCode().toLowerCase() : "branch-" + branch.getId();
    }

    private static ResponseEntity<byte[]> file(byte[] body, MediaType type, String filename) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }
}
