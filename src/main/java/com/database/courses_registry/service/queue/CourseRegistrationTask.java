package com.database.courses_registry.service.queue;


import com.database.courses_registry.dto.RegisterResult;
import com.database.courses_registry.model.RegistrationStatus;
import com.database.courses_registry.repository.RegistrationRepository;
import com.database.courses_registry.service.slot.CourseSlotService;
import io.micrometer.observation.annotation.Observed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

@Slf4j
@RequiredArgsConstructor
public class CourseRegistrationTask implements Runnable {
    private final Integer courseId;
    private final Integer studentId;
    private final CourseSlotService courseSlotService;
    private final Consumer<RegistrationStatus> callback;
    private final RegistrationRepository registrationRepository;

    @Qualifier("asyncDbExecutor")
    private final java.util.concurrent.Executor asyncDbExecutor;

    @Override
    @Observed(name = "courseRegistrationTask")
    public void run() {

        CourseSlotService.CourseRegistrationResult luaResult = courseSlotService.registerCourseAtomic(courseId, studentId);
        RegisterResult result = convertLuaResultToRegisterResult(luaResult, courseId);

        if (result.getStatus() == RegistrationStatus.ENROLLED) {
            persistRegistrationAsync(studentId, courseId);
            log.info("Successfully registered student {} for course {}", studentId, courseId);
        }

        callback.accept(result.getStatus());
    }

    private void persistRegistrationAsync(Integer studentId, Integer courseId) {
        CompletableFuture.runAsync(
                () -> persistRegistrationObserved(studentId, courseId),
                asyncDbExecutor
        );
    }


    private RegisterResult convertLuaResultToRegisterResult(CourseSlotService.CourseRegistrationResult luaResult, Integer courseId) {
        RegisterResult result = new RegisterResult();
        result.setCourseId(courseId);

        if (luaResult.isSuccess()) {
            result.setStatus(RegistrationStatus.ENROLLED);
        } else if (luaResult.isAlreadyRegistered()) {
            result.setStatus(RegistrationStatus.ALREADY_ENROLLED);
        } else if (luaResult.isNoSlots()) {
            result.setStatus(RegistrationStatus.FULLED);
        } else {
            result.setStatus(RegistrationStatus.FAILED);
        }

        return result;

    }
    @Observed(name = "persistRegistrationAsync")
    private void persistRegistrationObserved(Integer studentId, Integer courseId) {
        try {
            int rowsAffected = registrationRepository.upsertRegistration(
                    studentId, courseId, RegistrationStatus.ENROLLED.name()
            );

            if (rowsAffected == 0) {
                log.warn("Database upsert failed for student {} course {}", studentId, courseId);
                compensateFailedDatabaseOperation(studentId, courseId);
            } else {
                log.debug(
                        "Successfully persisted registration for student {} course {}",
                        studentId, courseId
                );
            }

        } catch (Exception e) {
            log.error(
                    "Database error for student {} course {}: {}",
                    studentId, courseId, e.getMessage(), e
            );
            compensateFailedDatabaseOperation(studentId, courseId);
        }
    }

    private void compensateFailedDatabaseOperation(Integer studentId, Integer courseId) {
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
