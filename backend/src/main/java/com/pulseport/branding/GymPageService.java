package com.pulseport.branding;

import com.pulseport.audit.Audited;
import com.pulseport.branding.dto.GymPageDto;
import com.pulseport.branding.dto.GymPageRequest;
import com.pulseport.branding.dto.GymPhotoDto;
import com.pulseport.branding.dto.PublicGymPageDto;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PlanBenefits;
import com.pulseport.datarights.GymPurgeService;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The gym welcome page (add-on W1, D41): the Gym Owner edits what the page a branch QR opens shows;
 * {@link #publicPage} builds it for visitors. Only owner-entered fields, the branch's address and
 * phone, and plans valid at the branch are ever public.
 *
 * <p>Photos use six fixed slots; the slot is the image's public id ({@code gyms/{id}/photos/{slot}}),
 * so storage can never hold more than six per gym and a purged gym's photos are found without the
 * database. Uploads to the provider run outside any transaction.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GymPageService {

    /** Stored photos fit 1600 x 1600: sharp on phones and tablets, small on the free storage plan. */
    static final int PHOTO_PIXELS = 1600;
    private static final List<String> DAYS = List.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");
    private static final Set<String> FACILITIES = Arrays.stream(GymFacility.values()).map(Enum::name).collect(Collectors.toSet());

    private final GymPageRepository pageRepository;
    private final GymPhotoRepository photoRepository;
    private final MembershipPlanRepository planRepository;
    private final ImageStorage imageStorage;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    static String photoId(Long gymId, int slot) {
        return "gyms/" + gymId + "/photos/" + slot;
    }

    // ---- Owner ------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public GymPageDto get() {
        return dto(ownGymId());
    }

    @Transactional
    @Audited(action = "GYM_PAGE_UPDATED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()")
    public Saved update(GymPageRequest request) {
        Long gymId = ownGymId();
        List<String> facilities = facilities(request.facilities());
        List<OpeningDay> hours = openingHours(request.openingHours());
        GymPage page = pageRepository.findById(gymId).orElseGet(() -> GymPage.builder().gymId(gymId).build());
        page.setTagline(text(request.tagline()));
        page.setAbout(text(request.about()));
        page.setWelcomeMessage(text(request.welcomeMessage()));
        page.setFacilities(facilities);
        page.setOpeningHours(hours);
        page.setWhatsapp(text(request.whatsapp()));
        String instagram = text(request.instagram());
        page.setInstagram(instagram == null ? null : instagram.replaceFirst("^@", ""));
        page.setWebsite(text(request.website()));
        page.setOfferTitle(text(request.offerTitle()));
        page.setOfferDetails(text(request.offerDetails()));
        page.setOfferEndsOn(request.offerEndsOn());
        page.setShowPrices(request.showPrices() == null || request.showPrices());
        page.setUpdatedAt(Instant.now(clock));
        pageRepository.save(page);
        return new Saved(gymId, dto(gymId));
    }

    /** Result of a change; gymId feeds the audit row. */
    public record Saved(Long gymId, GymPageDto page) {}

    /**
     * Stores the image in the first free slot, then records it. Two uploads racing for one slot: the
     * unique (gym, slot) key lets one win; the other is told to try again.
     */
    @Audited(action = "GYM_PHOTO_ADDED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()")
    public Saved addPhoto(MultipartFile file, String caption) {
        Long gymId = ownGymId();
        ImageUploads.Image image = ImageUploads.check(file);
        if (caption != null && caption.trim().length() > 80) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Use at most 80 characters",
                    List.of(new ApiResponse.FieldErrorItem("caption", "Use at most 80 characters")));
        }
        List<GymPhoto> photos = photoRepository.findByGymIdOrderByPositionAscIdAsc(gymId);
        if (photos.size() >= GymPhoto.MAX_PHOTOS) {
            throw ImageUploads.invalid("A gym page can have at most " + GymPhoto.MAX_PHOTOS + " photos. Remove one first.");
        }
        Set<Integer> used = photos.stream().map(p -> (int) p.getSlot()).collect(Collectors.toSet());
        int slot = 1;
        while (used.contains(slot)) {
            slot++;
        }
        String url;
        try {
            url = imageStorage.upload(photoId(gymId, slot), image.bytes(), image.type().mediaType, PHOTO_PIXELS);
        } catch (ImageStorage.ImageStorageException e) {
            log.warn("Photo upload for gym {} failed: {}", gymId, e.getMessage());
            throw new BusinessException(ErrorCode.STORAGE_UNAVAILABLE, "The photo could not be stored. Please try again later");
        }
        int position = photos.stream().mapToInt(GymPhoto::getPosition).max().orElse(-1) + 1;
        try {
            photoRepository.saveAndFlush(GymPhoto.builder().gymId(gymId).slot((short) slot).url(url)
                    .caption(text(caption)).position((short) position).createdAt(Instant.now(clock)).build());
        } catch (DataIntegrityViolationException concurrentUpload) {
            throw new BusinessException(ErrorCode.DUPLICATE, "Another photo was added at the same moment. Please try again.");
        }
        return new Saved(gymId, get());
    }

    @Transactional
    @Audited(action = "GYM_PHOTO_UPDATED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()")
    public Saved caption(Long photoId, String caption) {
        GymPhoto photo = ownPhoto(photoId);
        photo.setCaption(text(caption));
        photoRepository.save(photo);
        return new Saved(photo.getGymId(), dto(photo.getGymId()));
    }

    /** New order: every photo id of the gym exactly once. */
    @Transactional
    @Audited(action = "GYM_PHOTOS_REORDERED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()")
    public Saved reorder(List<Long> photoIds) {
        Long gymId = ownGymId();
        List<GymPhoto> photos = photoRepository.findByGymIdOrderByPositionAscIdAsc(gymId);
        Map<Long, GymPhoto> byId = photos.stream().collect(Collectors.toMap(GymPhoto::getId, p -> p));
        if (photoIds.size() != photos.size() || !byId.keySet().equals(new HashSet<>(photoIds))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Send every photo of the gym once",
                    List.of(new ApiResponse.FieldErrorItem("photoIds", "Send every photo of the gym once")));
        }
        for (int i = 0; i < photoIds.size(); i++) {
            byId.get(photoIds.get(i)).setPosition((short) i);
        }
        photoRepository.saveAll(photos);
        return new Saved(gymId, dto(gymId));
    }

    @Audited(action = "GYM_PHOTO_REMOVED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()")
    public Saved removePhoto(Long photoId) {
        GymPhoto photo = ownPhoto(photoId);
        photoRepository.delete(photo);
        deleteQuietly(photo.getGymId(), photo.getSlot());
        return new Saved(photo.getGymId(), get());
    }

    /** A purged gym's photos go too (M6.2 hard delete): every slot, whatever the database said. */
    @EventListener
    public void onGymPurged(GymPurgeService.GymPurged event) {
        for (int slot = 1; slot <= GymPhoto.MAX_PHOTOS; slot++) {
            deleteQuietly(event.gymId(), slot);
        }
    }

    // ---- Public -----------------------------------------------------------------------------

    /** The welcome page for a branch QR; the caller has already resolved the token to gym and branch. */
    @Transactional(readOnly = true)
    public PublicGymPageDto publicPage(Gym gym, Branch branch) {
        GymPage page = pageRepository.findById(gym.getId()).orElseGet(() -> GymPage.builder().gymId(gym.getId()).build());
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        PublicGymPageDto.Offer offer = page.getOfferTitle() == null
                || (page.getOfferEndsOn() != null && page.getOfferEndsOn().isBefore(today))
                ? null : new PublicGymPageDto.Offer(page.getOfferTitle(), page.getOfferDetails(), page.getOfferEndsOn());
        List<PublicGymPageDto.Photo> photos = photoRepository.findByGymIdOrderByPositionAscIdAsc(gym.getId()).stream()
                .map(p -> new PublicGymPageDto.Photo(p.getUrl(), p.getCaption())).toList();
        List<PublicGymPageDto.Plan> plans = planRepository.findPublicPlans(gym.getId(), branch.getId()).stream()
                .map(p -> new PublicGymPageDto.Plan(p.getName(), p.getDurationDays(), page.isShowPrices() ? p.getPrice() : null,
                        p.getAccessType().name(), p.getDescription(), PlanBenefits.orEmpty(p.getBenefits())))
                .toList();
        String address = String.join(", ", java.util.stream.Stream.of(branch.getAddress(), branch.getCity())
                .filter(s -> s != null && !s.isBlank()).toList());
        return new PublicGymPageDto(gym.getGymCode(), gym.getLogoUrl(), page.getTagline(), page.getAbout(), page.getWelcomeMessage(),
                List.copyOf(page.getFacilities()), List.copyOf(page.getOpeningHours()), address.isEmpty() ? null : address,
                branch.getLatitude(), branch.getLongitude(), branch.getMapUrl(),
                branch.getPhone(), page.getWhatsapp(), page.getInstagram(), page.getWebsite(), offer, photos, plans);
    }

    // ---- Internals --------------------------------------------------------------------------

    private GymPageDto dto(Long gymId) {
        GymPage page = pageRepository.findById(gymId).orElseGet(() -> GymPage.builder().gymId(gymId).build());
        List<GymPhotoDto> photos = photoRepository.findByGymIdOrderByPositionAscIdAsc(gymId).stream().map(GymPhotoDto::from).toList();
        return GymPageDto.from(page, photos, GymPhoto.MAX_PHOTOS);
    }

    private static Long ownGymId() {
        Long gymId = TenantContext.getGymId();
        if (gymId == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Gym not found");
        }
        return gymId;
    }

    private GymPhoto ownPhoto(Long id) {
        GymPhoto photo = photoRepository.findById(id).orElse(null);
        return tenantGuard.check(photo, GymPhoto::getGymId);
    }

    private void deleteQuietly(Long gymId, int slot) {
        if (!imageStorage.configured()) {
            return;
        }
        try {
            imageStorage.delete(photoId(gymId, slot));
        } catch (RuntimeException e) {
            log.warn("Photo {} of gym {} was not deleted from image storage: {}", slot, gymId, e.getMessage());
        }
    }

    private static List<String> facilities(List<String> codes) {
        if (codes == null) {
            return new ArrayList<>();
        }
        List<String> clean = new ArrayList<>(new LinkedHashSet<>(codes));
        if (!FACILITIES.containsAll(clean)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Unknown facility",
                    List.of(new ApiResponse.FieldErrorItem("facilities", "Choose facilities from the list")));
        }
        return clean;
    }

    /** Empty, or all seven days once each; an open day needs opening and closing times, closing later. */
    private static List<OpeningDay> openingHours(List<OpeningDay> days) {
        if (days == null || days.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> seen = days.stream().map(OpeningDay::day).collect(Collectors.toSet());
        if (days.size() != DAYS.size() || !seen.containsAll(DAYS)) {
            throw hoursError("Give the hours for all seven days");
        }
        List<OpeningDay> ordered = new ArrayList<>();
        for (String day : DAYS) {
            OpeningDay d = days.stream().filter(x -> x.day().equals(day)).findFirst().orElseThrow();
            if (d.closed()) {
                ordered.add(new OpeningDay(day, true, null, null));
                continue;
            }
            if (d.opens() == null || d.closes() == null || !LocalTime.parse(d.closes()).isAfter(LocalTime.parse(d.opens()))) {
                throw hoursError("On " + day + " the closing time must be after the opening time");
            }
            ordered.add(d);
        }
        return ordered;
    }

    private static BusinessException hoursError(String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem("openingHours", message)));
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
