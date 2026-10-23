package com.pulseport.classes;

import com.pulseport.classes.dto.ClassDtos.AttendanceRequest;
import com.pulseport.classes.dto.ClassDtos.BookRequest;
import com.pulseport.classes.dto.ClassDtos.BookingDto;
import com.pulseport.classes.dto.ClassDtos.ClassDto;
import com.pulseport.classes.dto.ClassDtos.ClassRequest;
import com.pulseport.classes.dto.ClassDtos.OccurrenceDto;
import com.pulseport.classes.dto.ClassDtos.RosterDto;
import com.pulseport.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Classes", description = "Weekly class schedule, member booking with waitlist and class attendance (M7.6, feature CLASSES)")
public class ClassController {

    private static final String GATE = " Needs CLASSES on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";
    private static final String STAFF = "hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')";

    private final ClassService classService;

    @GetMapping("/manage/classes")
    @PreAuthorize(STAFF)
    @Operation(summary = "List classes", description = "Weekly schedule by day and time. Gym Owner: all or one branch; Branch Admin: own branch." + GATE)
    public ApiResponse<List<ClassDto>> classes(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(classService.classes(branchId));
    }

    @PostMapping("/manage/classes")
    @PreAuthorize(STAFF)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a class", description = "Day 1-7 (Monday first), start time, 15-240 minutes, capacity 1-200, optional trainer." + GATE)
    public ApiResponse<ClassDto> create(@Valid @RequestBody ClassRequest request) {
        return ApiResponse.success(classService.create(request), "Class added");
    }

    @PutMapping("/manage/classes/{id}")
    @PreAuthorize(STAFF)
    @Operation(summary = "Edit a class", description = "Existing bookings stay. 404 outside scope." + GATE)
    public ApiResponse<ClassDto> update(@PathVariable Long id, @Valid @RequestBody ClassRequest request) {
        return ApiResponse.success(classService.update(id, request), "Class updated");
    }

    @GetMapping("/manage/classes/week")
    @PreAuthorize(STAFF)
    @Operation(summary = "Class occurrences for 7 days", description = "From `from` (default today) with booked and waitlist counts." + GATE)
    public ApiResponse<List<OccurrenceDto>> week(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                 @RequestParam(required = false) Long branchId) {
        return ApiResponse.success(classService.week(from, branchId));
    }

    @GetMapping("/manage/classes/{id}/roster")
    @PreAuthorize(STAFF)
    @Operation(summary = "Class roster for a date", description = "Booked places then the waitlist in order." + GATE)
    public ApiResponse<RosterDto> roster(@PathVariable Long id, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(classService.roster(id, date));
    }

    @PatchMapping("/manage/class-bookings/{id}")
    @PreAuthorize(STAFF)
    @Operation(summary = "Mark class attendance", description = "ATTENDED or NO_SHOW once the class has started; BOOKED undoes." + GATE)
    public ApiResponse<BookingDto> mark(@PathVariable Long id, @Valid @RequestBody AttendanceRequest request) {
        return ApiResponse.success(classService.mark(id, request.status()));
    }

    @GetMapping("/me/classes")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Classes I can book", description = "The next 7 days at branches my membership covers, with my booking status." + GATE)
    public ApiResponse<List<OccurrenceDto>> mine() {
        return ApiResponse.success(classService.mySchedule());
    }

    @PostMapping("/me/classes/{id}/book")
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Book a class",
            description = "A date the class runs on, not started, up to 7 days ahead, covered and not frozen. Full classes put the "
                    + "booking on the waitlist (status WAITLISTED). 409 DUPLICATE when already booked." + GATE)
    public ApiResponse<BookingDto> book(@PathVariable Long id, @Valid @RequestBody BookRequest request) {
        BookingDto booking = classService.book(id, request.date());
        return ApiResponse.success(booking, "WAITLISTED".equals(booking.status()) ? "Added to the waitlist" : "Booked");
    }

    @PostMapping("/me/class-bookings/{id}/cancel")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Cancel my booking",
            description = "Until 2 hours before the class (a waitlist place any time); the first on the waitlist gets the spot and an "
                    + "in-app notification.")
    public ApiResponse<BookingDto> cancel(@PathVariable Long id) {
        return ApiResponse.success(classService.cancel(id), "Booking cancelled");
    }
}
