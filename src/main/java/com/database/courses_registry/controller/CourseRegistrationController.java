package com.database.courses_registry.controller;

import com.database.courses_registry.CustomMetrics.TimedMetric;
import com.database.courses_registry.cache.CacheService;
import com.database.courses_registry.dto.RegisterRequest;
import com.database.courses_registry.dto.RegisterResponse;
import com.database.courses_registry.dto.RegisterResult;
import com.database.courses_registry.dto.StudentCoursesResponse;
import com.database.courses_registry.service.CourseRegisterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/courses")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Course Registration", description = "Course Registration Management API")
public class CourseRegistrationController {
    private final CourseRegisterService courseRegisterService;
    private final CacheService cacheService;

    @PostMapping(path = "/register", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @TimedMetric
    public CompletableFuture<ResponseEntity<RegisterResponse>> registerForCourses(
            @Valid @RequestBody RegisterRequest request) {

        CompletableFuture<List<RegisterResult>> future =
                courseRegisterService.registerCoursesBatch(
                        request.getStudentId(),
                        request.getCourseIds());

        return future.thenApply(results -> {
            RegisterResponse response = new RegisterResponse();
            response.setStudentId(request.getStudentId());
            response.setResults(results);
            return ResponseEntity.ok(response);
        });
    }

    @GetMapping("/students/{studentId}")
    public ResponseEntity<StudentCoursesResponse> getStudentCourses(
            @PathVariable Integer studentId) {
        
        log.info("Getting registered courses for student: {}", studentId);
        
        try {
            List<StudentCoursesResponse.CourseRegistrationInfo> courses = courseRegisterService.getStudentCourses(studentId);
            StudentCoursesResponse response = new StudentCoursesResponse();
            response.setStudentId(studentId);
            response.setCourses(courses);
            response.setTotalCourses(courses.size());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error getting courses for student {}: {}", studentId, e.getMessage(), e);
            
            StudentCoursesResponse errorResponse = new StudentCoursesResponse();
            errorResponse.setStudentId(studentId);
            errorResponse.setCourses(List.of());
            errorResponse.setTotalCourses(0);

            return ResponseEntity.ok(errorResponse);
        }
    }
}
