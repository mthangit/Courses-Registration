package com.database.courses_registry.service;

import com.database.courses_registry.cache.CacheService;
import com.database.courses_registry.dto.CoursesDetail;
import com.database.courses_registry.model.Course;
import com.database.courses_registry.repository.CoursesRepository;
import com.database.courses_registry.service.slot.CourseSlotService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@AllArgsConstructor
@Slf4j
public class CourseWarmupService {

    private final CoursesRepository coursesRepository;
    private final CourseSlotService courseSlotService;
    private final CacheService cacheService;

    public void warmupCourseSlots() {
        try {
            List<Course> courses = coursesRepository.findAll();

            int warmedUpCount = 0;
            for (Course course : courses) {

                if (warmedUpCount >= 300) {
                    break;
                }

                courseSlotService.setAvailableSlots(course.getId(), course.getSlots());
                warmedUpCount++;}

        } catch (Exception e) {
            throw new RuntimeException("Can not warmup cache: " + e.getMessage());
        }
    }

     public String getCacheStatus() {
        try {
            List<Course> courses = coursesRepository.findAll();
            StringBuilder status = new StringBuilder();
            
            status.append("=== Cache Status ===\n");
            status.append("Tổng số courses trong DB: ").append(courses.size()).append("\n");
            
            int cachedCount = 0;
            for (Course course : courses) {
                Integer cachedSlots = courseSlotService.getAvailableSlots(course.getId());
                if (cachedSlots > 0) {
                    cachedCount++;
                }
                status.append(String.format("Course ID %d: DB=%d slots, Cache=%d slots\n", 
                             course.getId(), course.getSlots(), cachedSlots));
            }
            
            status.append("Số courses đã cache: ").append(cachedCount).append("/").append(courses.size());
            
            return status.toString();
            
        } catch (Exception e) {
            log.error("Lỗi khi lấy cache status", e);
            return "Lỗi khi lấy thông tin cache: " + e.getMessage();
        }
    }

    public void warmUpAllCoursesDetail() {
        try {
            List<Course> courses = coursesRepository.findAll();
            List<CoursesDetail> coursesDetails = courses.stream()
                    .map(course -> new CoursesDetail(course.getId(), course.getName()))
                    .toList();
            cacheService.setCoursesDetails(coursesDetails);
            log.info("Bắt đầu warmup cache cho tất cả courses");

        } catch (Exception e) {
            log.error("Lỗi khi warmup cache cho tất cả courses", e);
            throw new RuntimeException("Không thể warmup cache cho tất cả courses: " + e.getMessage());
        }
    }
}