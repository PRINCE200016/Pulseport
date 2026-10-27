package com.pulseport.enquiry;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PhoneNumbers;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.platform.PlanFeature;
import com.pulseport.gym.PlanFeatureGuard;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

/**
 * Trial pass check-in (D76): the guest scans the branch check-in QR and enters the trial code and their
 * phone. Only at the enquiry's branch, only on the trial days, once a day (a repeat scan returns the
 * visit). An unknown code, a wrong phone or another gym are the same 404, so codes cannot be probed.
 */
@Service
@RequiredArgsConstructor
public class TrialCheckInService {

    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;
    private final EnquiryRepository enquiryRepository;
    private final TrialVisitRepository visitRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final Clock clock;

    @Schema(name = "TrialCheckInResult")
    public record Result(boolean alreadyCheckedIn, String gymName, String branchName, String guestName, Instant checkInAt,
                         LocalDate trialEnd) {}

    @Transactional
    public Result checkIn(String checkinToken, String trialCode, String phone) {
        BusinessException unknown = new BusinessException(ErrorCode.NOT_FOUND, "No trial pass with this code and phone");
        Branch branch = branchRepository.findByCheckinToken(checkinToken.trim()).orElseThrow(() -> unknown);
        Enquiry e = enquiryRepository.findByTrialCodeNative(trialCode.trim().toUpperCase(Locale.ROOT))
                .filter(x -> x.getGymId().equals(branch.getGymId()))
                .filter(x -> x.getPhone().equals(PhoneNumbers.normalize(phone)))
                .orElseThrow(() -> unknown);
        if (!planFeatureGuard.has(branch.getGymId(), PlanFeature.ENQUIRIES)) throw unknown;
        if (!e.getBranchId().equals(branch.getId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Your trial pass is for another branch");
        }
        if (branch.getStatus() != BranchStatus.ACTIVE || !Boolean.TRUE.equals(branch.getAttendanceEnabled())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "This branch does not record visits right now");
        }
        Gym gym = gymRepository.findById(branch.getGymId()).orElseThrow(() -> unknown);
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        boolean trial = e.getStatus() == EnquiryStatus.TRIAL && e.getTrialStart() != null;
        if (trial && today.isBefore(e.getTrialStart())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Your trial pass starts on " + e.getTrialStart());
        }
        if (!trial || today.isAfter(e.getTrialEnd())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Your trial pass has ended. Ask at the desk about joining.");
        }
        TrialVisit earlier = visitRepository.findOnDay(e.getId(), today).orElse(null);
        if (earlier != null) {
            return new Result(true, gym.getName(), branch.getName(), e.getName(), earlier.getCheckInAt(), e.getTrialEnd());
        }
        TrialVisit saved = visitRepository.save(TrialVisit.builder().gymId(e.getGymId()).branchId(branch.getId()).enquiryId(e.getId())
                .visitDate(today).checkInAt(Instant.now(clock)).build());
        return new Result(false, gym.getName(), branch.getName(), e.getName(), saved.getCheckInAt(), e.getTrialEnd());
    }
}
