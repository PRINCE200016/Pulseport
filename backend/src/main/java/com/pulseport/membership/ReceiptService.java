package com.pulseport.membership;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PublicUrls;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.ScopedMembers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Payment receipts of memberships (D70): the PDF for staff (members in scope) and for the member
 * (their own), and short-lived signed links to it that need no bearer token. Only a membership with
 * a recorded payment (a receipt number) has a receipt; others are 404.
 */
@Service
@RequiredArgsConstructor
public class ReceiptService {

    private final MemberMembershipRepository membershipRepository;
    private final MembershipPlanRepository planRepository;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final ScopedMembers scopedMembers;
    private final CurrentMember currentMember;
    private final ReceiptPdf receiptPdf;
    private final ReceiptLinks receiptLinks;
    private final PublicUrls publicUrls;

    public record Pdf(String receiptNo, byte[] content) {}

    public record Link(String url, Instant expiresAt) {}

    @Transactional(readOnly = true)
    public Pdf forStaff(Long membershipId, String lang) {
        return render(staffScoped(membershipId), lang);
    }

    @Transactional(readOnly = true)
    public Pdf forMember(Long membershipId, String lang) {
        return render(ownMembership(membershipId), lang);
    }

    @Transactional(readOnly = true)
    public Link staffLink(Long membershipId, String lang) {
        return link(staffScoped(membershipId), lang);
    }

    @Transactional(readOnly = true)
    public Link memberLink(Long membershipId, String lang) {
        return link(ownMembership(membershipId), lang);
    }

    /** The PDF of a signed link; an unknown, altered or expired token is 404 without saying which. */
    @Transactional(readOnly = true)
    public Pdf bySignedToken(String token) {
        BusinessException gone = new BusinessException(ErrorCode.NOT_FOUND, "This receipt link has expired. Ask for a new one.");
        ReceiptLinks.Claim claim = receiptLinks.parse(token).orElseThrow(() -> gone);
        MemberMembership membership = membershipRepository.findById(claim.membershipId()).orElseThrow(() -> gone);
        if (!receiptLinks.verify(claim, membership.getGymId()) || membership.getReceiptNo() == null) throw gone;
        return render(membership, claim.lang());
    }

    private MemberMembership staffScoped(Long membershipId) {
        MemberMembership membership = membershipRepository.findById(membershipId).orElseThrow(ReceiptService::notFound);
        // Scope follows the member, as for cancelling: out of scope is 404
        scopedMembers.require(membership.getMemberId());
        return withReceipt(membership);
    }

    private MemberMembership ownMembership(Long membershipId) {
        User member = currentMember.user();
        MemberMembership membership = membershipRepository.findById(membershipId)
                .filter(m -> Objects.equals(m.getMemberId(), member.getId()))
                .orElseThrow(ReceiptService::notFound);
        return withReceipt(membership);
    }

    private static MemberMembership withReceipt(MemberMembership membership) {
        if (membership.getReceiptNo() == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "No payment receipt for this membership");
        }
        return membership;
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "Membership not found");
    }

    private Link link(MemberMembership membership, String lang) {
        ReceiptLinks.Issued issued = receiptLinks.issue(membership.getId(), membership.getGymId(), lang);
        return new Link(publicUrls.receipt(issued.token()), issued.expiresAt());
    }

    private Pdf render(MemberMembership m, String lang) {
        Gym gym = gymRepository.findById(m.getGymId()).orElseThrow(ReceiptService::notFound);
        Branch branch = branchRepository.findById(m.getBranchId()).orElse(null);
        User member = userRepository.findById(m.getMemberId()).orElse(null);
        String planName = planRepository.findById(m.getPlanId()).map(MembershipPlan::getName).orElse(null);
        String address = branch == null ? null : branch.getCity() == null ? branch.getAddress()
                : branch.getAddress() == null ? branch.getCity() : branch.getAddress() + ", " + branch.getCity();
        ReceiptPdf.Data data = new ReceiptPdf.Data(gym.getName(), branch != null ? branch.getName() : "", address,
                branch != null ? branch.getPhone() : null, m.getReceiptNo(),
                m.getCreatedAt().atZone(ZoneId.of(gym.getTimezone())).toLocalDate(),
                member != null ? member.getFullName() : "", member != null ? member.getUserCode() : null, planName,
                m.getStartDate(), m.getEndDate(), m.getAmount(), m.getPaymentMode(), m.getStatus() == MembershipStatus.CANCELLED);
        return new Pdf(m.getReceiptNo(), receiptPdf.render(data, lang));
    }
}
