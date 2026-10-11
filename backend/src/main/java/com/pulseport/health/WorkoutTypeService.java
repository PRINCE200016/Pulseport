package com.pulseport.health;

import com.pulseport.audit.Audited;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.health.dto.WorkoutTypeDto;
import com.pulseport.health.dto.WorkoutTypeRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * The platform workout-type master list (spec Appendix A). Changing a MET value affects only
 * workouts saved afterwards: stored workout calories are never recalculated (spec 8.4).
 */
@Service
@RequiredArgsConstructor
public class WorkoutTypeService {

    private final WorkoutTypeRepository workoutTypeRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<WorkoutTypeDto> all() {
        return workoutTypeRepository.findAll(Sort.by("name")).stream().map(WorkoutTypeDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<WorkoutTypeDto> active() {
        return workoutTypeRepository.findByActiveTrueOrderByNameAsc().stream().map(WorkoutTypeDto::from).toList();
    }

    @Transactional
    @Audited(action = "WORKOUT_TYPE_CREATED", targetType = "WORKOUT_TYPE", targetId = "#result.id()",
            details = "{name: #result.name(), metValue: #result.metValue()}")
    public WorkoutTypeDto create(WorkoutTypeRequest request) {
        String name = request.name().trim();
        if (workoutTypeRepository.nameTaken(name, null)) {
            throw duplicate();
        }
        return WorkoutTypeDto.from(workoutTypeRepository.save(WorkoutType.builder()
                .name(name).metValue(request.metValue()).active(request.active() == null || request.active())
                .createdAt(Instant.now(clock)).build()));
    }

    @Transactional
    @Audited(action = "WORKOUT_TYPE_UPDATED", targetType = "WORKOUT_TYPE", targetId = "#id",
            details = "{name: #result.name(), metValue: #result.metValue(), active: #result.active()}")
    public WorkoutTypeDto update(Long id, WorkoutTypeRequest request) {
        WorkoutType type = workoutTypeRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Workout type not found"));
        String name = request.name().trim();
        if (workoutTypeRepository.nameTaken(name, id)) {
            throw duplicate();
        }
        type.setName(name);
        type.setMetValue(request.metValue());
        if (request.active() != null) {
            type.setActive(request.active());
        }
        type.setUpdatedAt(Instant.now(clock));
        return WorkoutTypeDto.from(workoutTypeRepository.save(type));
    }

    private static BusinessException duplicate() {
        return new BusinessException(ErrorCode.DUPLICATE, "A workout type with this name already exists",
                List.of(new ApiResponse.FieldErrorItem("name", "Name is already used")));
    }
}
