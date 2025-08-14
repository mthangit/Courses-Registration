package com.database.courses_registry.controller;

import com.database.courses_registry.service.CourseWarmupService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/courses/warmup")
@AllArgsConstructor
@Slf4j
public class CoursesWarmUpController {

    private final CourseWarmupService courseWarmupService;

    @GetMapping("/all")
    public ResponseEntity<String> warmupAllCourseSlots() {
        try {
            courseWarmupService.warmupCourseSlots();
            return ResponseEntity.ok("Warmup cache thành công cho tất cả courses");
        } catch (Exception e) {
            log.error("Lỗi khi warmup cache", e);
            return ResponseEntity.internalServerError()
                    .body("Lỗi warmup cache: " + e.getMessage());
        }
    }

    @GetMapping("/status")
    public ResponseEntity<String> getCacheStatus() {
        try {
            String status = courseWarmupService.getCacheStatus();
            return ResponseEntity.ok(status);
        } catch (Exception e) {
            log.error("Lỗi khi lấy cache status", e);
            return ResponseEntity.internalServerError()
                    .body("Lỗi khi lấy thông tin cache: " + e.getMessage());
        }
    }

    @GetMapping("/details")
    public ResponseEntity<String> warmupCoursesDetails() {
        try {
            courseWarmupService.warmUpAllCoursesDetail();
            return ResponseEntity.ok("Warmup cache thành công cho chi tiết courses");
        } catch (Exception e) {
            log.error("Lỗi khi warmup cache chi tiết courses", e);
            return ResponseEntity.internalServerError()
                    .body("Lỗi warmup cache chi tiết courses: " + e.getMessage());
        }
    }
}
