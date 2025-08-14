package com.database.courses_registry.controller;

import com.database.courses_registry.dto.CoursesPageResponse;
import com.database.courses_registry.service.CourseListService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/courses")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Course List Management", description = "APIs for retrieving course listings with slot information")
public class CourseListController {

    private final CourseListService courseListService;

    @GetMapping
    public ResponseEntity<CoursesPageResponse> getCoursesPaginated(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        try {
            CoursesPageResponse response = courseListService.getCoursesPaginated(page, size);

            log.info("Successfully retrieved {} courses for page {} (total: {})",
                    response.getCourses().size(), page, response.getTotalElements());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error getting paginated courses for page {} size {}: {}", page, size, e.getMessage(), e);
            CoursesPageResponse errorResponse = CoursesPageResponse.builder()
                    .courses(List.of())
                    .currentPage(page)
                    .pageSize(size)
                    .totalElements(0)
                    .totalPages(0)
                    .hasNext(false)
                    .hasPrevious(false)
                    .build();

            return ResponseEntity.ok(errorResponse);
        }
    }
}
