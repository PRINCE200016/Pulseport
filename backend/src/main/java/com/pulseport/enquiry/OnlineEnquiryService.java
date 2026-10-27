package com.pulseport.enquiry;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.platform.PlanFeature;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.PhoneNumbers;
import com.pulseport.common.ValidationPatterns;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Set;

/**
 * Enquiries from the public gym page (D79): a NEW enquiry with source WEBSITE at the branch of the page,
 * follow-up today, and an in-app note to the branch staff and the owner. A second request from a phone
 * that already has an open enquiry in the gym adds a note to it instead of a duplicate. The hidden
 * "website" field is a honeypot: when a bot fills it, the answer is the same success and nothing is saved.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OnlineEnquiryService {

    static final Set<GymStatus> OPEN = EnumSet.of(GymStatus.ACTIVE, GymStatus.GRACE);

    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;
    private final EnquiryRepository enquiryRepository;
    private final EnquiryNoteRepository noteRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final NotificationService notificationService;
    private final Clock clock;

    @Schema(name = "OnlineEnquiryRequest")
    public record Request(
            @NotBlank(message = "Enter your name") @Size(min = 2, max = 100, message = "Name must be 2 to 100 characters") String name,
            @NotBlank(message = "Enter your phone number")
            @JsonDeserialize(using = PhoneNumbers.Json.class)
            @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
            @Email(message = "Invalid email format") @Size(max = 255) String email,
            @Size(max = 200, message = "At most 200 characters") String interest,
            @Schema(description = "Honeypot: leave empty; hidden from people") String website) {}

    /** Whether the page shows the enquiry form: the branch and gym take visitors and the plan has ENQUIRIES. */
    public boolean accepting(Branch branch, Gym gym) {
        return branch.getStatus() == BranchStatus.ACTIVE && OPEN.contains(gym.getStatus())
                && planFeatureGuard.has(gym.getId(), PlanFeature.ENQUIRIES);
    }

    @Transactional
    public void submit(String branchQrToken, Request request) {
        BusinessException unavailable = new BusinessException(ErrorCode.NOT_FOUND, "This gym is not taking enquiries online");
        Branch branch = branchRepository.findByMemberQrToken(branchQrToken).orElseThrow(() -> unavailable);
        Gym gym = gymRepository.findById(branch.getGymId()).orElseThrow(() -> unavailable);
        if (!accepting(branch, gym)) throw unavailable;
        if (request.website() != null && !request.website().isBlank()) {
            log.info("Online enquiry honeypot filled for gym {}; nothing saved", gym.getId());
            return;
        }
        Instant now = Instant.now(clock);
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        String interest = blankToNull(request.interest());
        Enquiry open = enquiryRepository.findOpenByPhone(gym.getId(), request.phone()).stream().findFirst().orElse(null);
        if (open != null) {
            noteRepository.save(EnquiryNote.builder().gymId(gym.getId()).enquiryId(open.getId())
                    .note("Asked again online" + (interest == null ? "" : ": " + interest))
                    .createdAt(now).build());
            open.setNextFollowUp(today);
            open.setUpdatedAt(now);
            return;
        }
        Enquiry saved = enquiryRepository.save(Enquiry.builder().gymId(gym.getId()).branchId(branch.getId()).name(request.name().trim())
                .phone(request.phone()).email(blankToNull(request.email())).source(EnquirySource.WEBSITE).interest(interest)
                .status(EnquiryStatus.NEW).nextFollowUp(today).createdAt(now).updatedAt(now).build());
        notificationService.notifyBranchStaff(gym.getId(), branch.getId(), NotificationType.ENQUIRY_ONLINE,
                "New online enquiry: " + saved.getName(),
                saved.getName() + " (+91 " + saved.getPhone() + ") asked about " + (interest == null ? "joining" : interest)
                        + " on the gym page. Follow up today.",
                "ENQUIRY_ONLINE:" + saved.getId());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
