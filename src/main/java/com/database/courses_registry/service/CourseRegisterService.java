package com.database.courses_registry.service;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import com.database.courses_registry.cache.CacheService;
import com.database.courses_registry.dto.CoursesDetail;
import com.database.courses_registry.dto.RegisterResult;
import com.database.courses_registry.dto.RegistrationBatchStatus;
import com.database.courses_registry.dto.StudentCoursesResponse;
import com.database.courses_registry.model.Registration;
import com.database.courses_registry.model.RegistrationStatus;
import com.database.courses_registry.repository.RegistrationRepository;
import com.database.courses_registry.service.queue.CourseQueueManager;
import com.database.courses_registry.service.queue.CourseRegistrationTask;
import com.database.courses_registry.service.queue.CoursesRegistrationBatchTask;
import com.database.courses_registry.service.slot.CourseSlotService;
import io.micrometer.observation.annotation.Observed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
@Slf4j
public class CourseRegisterService {
    private final CourseQueueManager courseQueueManager;
    private final CourseSlotService courseSlotService;
    private final RegistrationRepository registrationRepository;
    private final CacheService cacheService;

    @Qualifier("asyncDbExecutor")
    private final Executor asyncDbExecutor;

    private static final int MAX_QUEUE_SIZE = 30;
    private static final int TIMEOUT_SECONDS = 30;

    @Observed(name = "registerCourses")
    public CompletableFuture<List<RegisterResult>> registerCourses(Integer studentId, List<Integer> courseIds) {
        List<CompletableFuture<RegisterResult>> futures = courseIds.stream()
                .map(courseId -> registerSingleCourse(courseId, studentId))
                .toList();

        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .thenApply(ignored -> {
                    List<RegisterResult> results = futures.stream()
                            .map(CompletableFuture::join)
                            .collect(Collectors.toList());
                    
                    cacheService.addCoursesToStudentCache(studentId, results);
                    return results;
                })
                .exceptionally(throwable -> {
                    if (throwable instanceof TimeoutException) {
                        log.error("Registration timeout for student {} after {} seconds", studentId, TIMEOUT_SECONDS);
                    } else {
                        log.error("Registration failed for student {}: {}", studentId, throwable.getMessage());
                    }
                    
                    return courseIds.stream()
                        .map(courseId -> {
                            RegisterResult result = new RegisterResult();
                            result.setCourseId(courseId);
                            result.setStatus(RegistrationStatus.FULLED);
                            return result;
                        })
                        .collect(Collectors.toList());
                });
    }


    public CompletableFuture<List<RegisterResult>> registerCoursesBatch(Integer studentId, List<Integer> courseIds) {

        CompletableFuture<List<RegisterResult>> future = new CompletableFuture<>();

        Consumer<List<RegistrationBatchStatus>> callback = statuses -> {
            List<RegisterResult> results = statuses.stream()
                    .map(status -> {
                        RegisterResult result = new RegisterResult();
                        result.setStatus(status.getStatus());
                        result.setCourseId(status.getCourseId());
                        return result;
                    })
                    .collect(Collectors.toList());
            future.complete(results);
        };

        try {
            if (!courseQueueManager.tryEnqueueBatchTask(
                    courseIds,
                    studentId,
                    new CoursesRegistrationBatchTask(
                            courseIds, studentId, courseSlotService, callback, registrationRepository, asyncDbExecutor
                    ),
                    MAX_QUEUE_SIZE
            )) {
                log.info("Student Id {}: queue is full", studentId);
                List<RegisterResult> results = courseIds.stream()
                        .map(courseId -> {
                            RegisterResult result = new RegisterResult();
                            result.setCourseId(courseId);
                            result.setStatus(RegistrationStatus.FULLED);
                            return result;
                        })
                        .collect(Collectors.toList());
                future.complete(results);
                return future;
            }
        } catch (Exception e) {
            log.error("Failed to enqueue batch task for courses {}: {}", courseIds, e.getMessage());
            List<RegisterResult> results = courseIds.stream()
                    .map(courseId -> {
                        RegisterResult result = new RegisterResult();
                        result.setCourseId(courseId);
                        result.setStatus(RegistrationStatus.FAILED);
                        return result;
                    })
                    .collect(Collectors.toList());
            future.complete(results);
            return future;
        }
        
        return future.orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .thenApply(results -> {
                cacheService.addCoursesToStudentCache(studentId, results);
                return results;
            })
            .exceptionally(throwable -> {
                if (throwable instanceof TimeoutException) {
                    log.error("Batch registration timeout for student {} after {} seconds", studentId, TIMEOUT_SECONDS);
                }
                return courseIds.stream()
                    .map(courseId -> {
                        RegisterResult result = new RegisterResult();
                        result.setCourseId(courseId);
                        result.setStatus(RegistrationStatus.WAITLISTED);
                        return result;
                    })
                    .collect(Collectors.toList());
            });
    }


    @Observed(name = "registerSingleCourse")
    public CompletableFuture<RegisterResult> registerSingleCourse(Integer courseId, Integer studentId) {
        CompletableFuture<RegisterResult> future = new CompletableFuture<>();

        Consumer<RegistrationStatus> callback = status -> {
            RegisterResult result = new RegisterResult();
            result.setCourseId(courseId);
            result.setStatus(status);
            future.complete(result);
        };

        try {
            if (!courseQueueManager.tryEnqueueTask(
                    courseId,
                    new CourseRegistrationTask(
                            courseId, studentId, courseSlotService, callback, registrationRepository, asyncDbExecutor
                    ),
                    MAX_QUEUE_SIZE
            )) {
                log.info("Student Id {}: queue for course {} is full", studentId, courseId);
                RegisterResult result = new RegisterResult();
                result.setCourseId(courseId);
                result.setStatus(RegistrationStatus.FULLED);
                future.complete(result);
                return future;
            }
        } catch (Exception e){
            log.error("Failed to enqueue task for course {}: {}", courseId, e.getMessage());
            RegisterResult result = new RegisterResult();
            result.setCourseId(courseId);
            result.setStatus(RegistrationStatus.FAILED);
            future.complete(result);
            return future;
        }
        
        return future.orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .exceptionally(throwable -> {
                if (throwable instanceof TimeoutException) {
                    log.error("Single registration timeout for student {} course {} after {} seconds", studentId, courseId, TIMEOUT_SECONDS);
                } else {
                    log.error("Single registration failed for student {} course {}: {}", studentId, courseId, throwable.getMessage());
                }
                
                RegisterResult result = new RegisterResult();
                result.setCourseId(courseId);
                result.setStatus(RegistrationStatus.FAILED);
                return result;
            });
    }

    @Observed(name = "getStudentCourses")
    public List<StudentCoursesResponse.CourseRegistrationInfo> getStudentCourses(Integer studentId) {
        log.debug("Getting courses for student: {}", studentId);
        try {
            List<RegisterResult> cachedResults = cacheService.getStudentCourses(studentId);

            if (cachedResults.isEmpty()) {
                log.warn("Cache service returned null for student {}", studentId);

                List<Registration> registrations = registrationRepository.findByStudentId(studentId);
                if (registrations.isEmpty()) {
                    log.debug("No registrations found for student {}", studentId);
                    return new ArrayList<>();
                }

                return registrations.parallelStream()
                        .map(registration -> {
                            StudentCoursesResponse.CourseRegistrationInfo info = new StudentCoursesResponse.CourseRegistrationInfo();
                            info.setCourseId(registration.getCourse().getId());
                            info.setCourseName(registration.getCourse().getName());
                            info.setStatus(registration.getStatus());
                            return info;
                        })
                        .toList();
            }
            List<Integer> courseIds = cachedResults.stream()
                    .map(RegisterResult::getCourseId)
                    .toList();
            if (courseIds.isEmpty()) {
                log.debug("No courses found for student {} in cache", studentId);
                return new ArrayList<>();
            }

            List<CoursesDetail> courseDetails = cacheService.getCourseDetails(courseIds);

            return courseDetails.parallelStream()
                    .map(detail -> {
                        StudentCoursesResponse.CourseRegistrationInfo info = new StudentCoursesResponse.CourseRegistrationInfo();
                        info.setCourseId(detail.getCourseId());
                        info.setCourseName(detail.getCourseName());
                        info.setStatus(cachedResults.stream()
                                .filter(result -> result.getCourseId().equals(detail.getCourseId()))
                                .findFirst()
                                .map(RegisterResult::getStatus)
                                .orElse(RegistrationStatus.FAILED));
                        return info;
                    })
                    .toList();
        } catch (Exception e) {
            log.debug("No courses found in cache for student {}", studentId);
            return new ArrayList<>();
        }
    }
}
