package com.database.courses_registry.service.queue;

import com.database.courses_registry.dto.RegistrationBatchStatus;
import com.database.courses_registry.model.RegistrationStatus;
import com.database.courses_registry.repository.RegistrationRepository;
import com.database.courses_registry.service.slot.CourseSlotService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Slf4j
@Getter
@RequiredArgsConstructor
public class CoursesRegistrationBatchTask implements Runnable{

    private final List<Integer> courseIds;
    private final Integer studentId;
    private final CourseSlotService courseSlotService;
    private final Consumer<List<RegistrationBatchStatus>> callback;
    private final RegistrationRepository registrationRepository;

    @Qualifier("asyncDbExecutor")
    private final Executor asyncDbExecutor;

    @Override
    public void run(){
        try{
            List<CourseSlotService.CourseRegistrationBatchResult> luaResults =
                    courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

            List<RegistrationBatchStatus> statuses = luaResults.stream()
                    .map(this::convertLuaBatchResultToStatus)
                    .collect(Collectors.toList());

            log.debug("Batch registration results for student {}: {}", studentId, statuses);

            List<Integer> successfulCourses = getSuccessfulCourseIds(statuses);

            log.debug("Successful courses for student {}: {}", studentId, successfulCourses);
            if (!successfulCourses.isEmpty()) {
                persistRegistrationsBatchAsync(studentId, successfulCourses);
            }

            callback.accept(statuses);

        } catch (Exception e){
            log.error("Batch registration failed for student {}: {}", studentId, e.getMessage(), e);
            List<RegistrationBatchStatus> failedStatuses = courseIds.stream()
                    .map(courseId -> new RegistrationBatchStatus(courseId, RegistrationStatus.FAILED))
                    .collect(Collectors.toList());
            callback.accept(failedStatuses);

        }
    }


    RegistrationBatchStatus convertLuaBatchResultToStatus(CourseSlotService.CourseRegistrationBatchResult luaResult) {
        if (luaResult.isSuccess()) {
            return new RegistrationBatchStatus(luaResult.getCourseId(), RegistrationStatus.ENROLLED);
        } else if (luaResult.isAlreadyRegistered()) {
            return new RegistrationBatchStatus(luaResult.getCourseId(), RegistrationStatus.ALREADY_ENROLLED);
        } else if (luaResult.isNoSlots()) {
            return new RegistrationBatchStatus(luaResult.getCourseId(), RegistrationStatus.FULLED);
        } else {
            return new RegistrationBatchStatus(luaResult.getCourseId(), RegistrationStatus.FAILED);
        }
    }


    List<Integer> getSuccessfulCourseIds(List<RegistrationBatchStatus> statuses) {
        return statuses.stream()
                .filter(status -> status.getStatus() == RegistrationStatus.ENROLLED)
                .map(RegistrationBatchStatus::getCourseId)
                .collect(Collectors.toList());
    }


    private void persistRegistrationsBatchAsync(Integer studentId, List<Integer> courseIds) {

        if (courseIds.isEmpty()) {
            log.info("No successful registrations to persist for student {}: {}", studentId, courseIds);
            return;
        }

        List<CompletableFuture<Void>> writeFutures = courseIds.stream()
                .map(courseId -> {
                    final Integer finalCourseId = courseId;
                    return CompletableFuture.runAsync(() -> {
                        try {
                            int rowsAffected = registrationRepository.upsertRegistration(
                                    studentId, finalCourseId, RegistrationStatus.ENROLLED.name());

                            if (rowsAffected <= 0) {
                                log.warn("DB upsert failed for student {} course {}", studentId, finalCourseId);
                                compensateFailedDatabaseOperation(studentId, finalCourseId);
                            } else {
                                log.debug("Successfully persisted registration: student={} course={}",
                                        studentId, finalCourseId);
                            }
                        } catch (Exception e) {
                            log.error("DB write failed for student {} course {}: {}",
                                    studentId, finalCourseId, e.getMessage(), e);
                            compensateFailedDatabaseOperation(studentId, finalCourseId);
                        }
                    }, asyncDbExecutor);
                })
                .toList();
    }


    void compensateFailedDatabaseOperation(Integer studentId, Integer courseId) {
        try {
            courseSlotService.incrementSlots(courseId);
            courseSlotService.removeRegisteredStudent(courseId, studentId);
            log.info("Compensated Redis state for student {} course {}", studentId, courseId);
        } catch (Exception e) {
            log.error("Failed to compensate Redis state for student {} course {}: {}",
                    studentId, courseId, e.getMessage(), e);
        }
    }


}
