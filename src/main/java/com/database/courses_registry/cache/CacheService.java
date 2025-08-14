package com.database.courses_registry.cache;

import com.database.courses_registry.dto.CoursesDetail;
import com.database.courses_registry.dto.CourseWithSlots;
import com.database.courses_registry.dto.CoursesPageResponse;
import com.database.courses_registry.dto.RegisterResult;
import com.database.courses_registry.model.RegistrationStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@AllArgsConstructor
@Slf4j
public class CacheService {
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private static final int CACHE_TTL_HOURS = 24 * 7;

    private String getStudentKey(Integer studentId) {
        return "student:courses" + studentId;
    }

    private String getCourseKey() {
        return "course:details";
    }

    public void addCoursesToStudentCache(Integer studentId, List<RegisterResult> newResults) {
        try {
            String hashKey = getStudentKey(studentId);

            Map<String, String> courseStatusMap = newResults.stream()
                    .collect(Collectors.toMap(
                            result -> String.valueOf(result.getCourseId()),
                            result -> result.getStatus().name()
                    ));

            if (!courseStatusMap.isEmpty()) {
                redisTemplate.opsForHash().putAll(hashKey, courseStatusMap);
                redisTemplate.expire(hashKey, CACHE_TTL_HOURS, TimeUnit.HOURS);

                log.debug("Added {} courses to cache for student {}", newResults.size(), studentId);
            }
        } catch (Exception e) {
            log.error("Failed to add courses to cache for student: {}", studentId, e);
        }
    }

    public void setCoursesDetails(List<CoursesDetail> coursesDetails) {
        try {
            String key = getCourseKey();
            Map<String, String> courseMap = coursesDetails.stream()
                    .collect(Collectors.toMap(
                            detail -> String.valueOf(detail.getCourseId()),
                            detail -> {
                                try {
                                    return objectMapper.writeValueAsString(detail);
                                } catch (Exception e) {
                                    log.error("Failed to serialize course detail for course {}: {}",
                                             detail.getCourseId(), e.getMessage());
                                    return "{}";
                                }
                            }
                    ));

            redisTemplate.opsForHash().putAll(key, courseMap);
            redisTemplate.expire(key, CACHE_TTL_HOURS, TimeUnit.HOURS);

            log.debug("Set {} course details in cache", coursesDetails.size());
        } catch (Exception e) {
            log.error("Failed to set course details in cache: {}", e.getMessage(), e);
        }
    }

    public List<CoursesDetail> getCourseDetails(List<Integer> courseIds) {
        try {
            List<CoursesDetail> courseDetails = new ArrayList<>();
            String key = getCourseKey();
            List<Object> ids = courseIds.stream()
                    .map(String::valueOf)
                    .collect(Collectors.toList());

            List<Object> cachedDetails = redisTemplate.opsForHash().multiGet(key, ids);

            for (int i = 0; i < courseIds.size(); i++) {
                Integer courseId = courseIds.get(i);
                Object cachedDetail = cachedDetails.get(i);

                if (cachedDetail != null) {
                    try {
                        CoursesDetail detail = objectMapper.readValue((String) cachedDetail, CoursesDetail.class);
                        courseDetails.add(detail);
                    } catch (Exception e) {
                        log.error("Failed to deserialize course detail for course {}: {}", courseId, e.getMessage());
                    }
                } else {
                    log.warn("No cache found for course ID: {}", courseId);
                }
            }
            return courseDetails;
        } catch (Exception e) {
            log.error("Failed to get course details: {}", e.getMessage(), e);
            return new ArrayList<>();
        }
    }

    public void removeCourseFromStudentCache(Integer studentId, Integer courseId) {
        try {
            String hashKey = getStudentKey(studentId);
            String courseIdStr = String.valueOf(courseId);

            redisTemplate.opsForHash().delete(hashKey, courseIdStr);

            log.debug("Removed course {} from cache for student {}", courseId, studentId);
        } catch (Exception e) {
            log.error("Failed to remove course from cache for student {} course {}: {}",
                    studentId, courseId, e.getMessage());
        }
    }

    public List<RegisterResult> getStudentCourses(Integer studentId) {
        try {
            String hashKey = getStudentKey(studentId);

            Map<Object, Object> entries = redisTemplate.opsForHash().entries(hashKey);

            if (entries.isEmpty()) {
                return new ArrayList<>();
            }

            return entries.entrySet().parallelStream()
                    .map(entry -> {
                        RegisterResult result = new RegisterResult();
                        result.setCourseId(Integer.valueOf((String) entry.getKey()));
                        result.setStatus(RegistrationStatus.valueOf((String) entry.getValue()));
                        return result;
                    })
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Failed to get courses for student: {}", studentId, e);
            return new ArrayList<>();
        }
    }

    public void clearAllCache() {
        try {
            log.info("Clearing all application cache");
            assert redisTemplate.getConnectionFactory() != null;
            redisTemplate.getConnectionFactory().getConnection().serverCommands();
            log.info("All application cache cleared successfully");
        } catch (Exception e) {
            log.error("Failed to clear all cache: {}", e.getMessage(), e);
        }
    }

    public CoursesPageResponse getCoursesPaginated(int page, int size) {
        try {
            String key = getCourseKey();

            Map<Object, Object> allCourses = redisTemplate.opsForHash().entries(key);

            if (allCourses.isEmpty()) {
                log.warn("No courses found in cache");
                return CoursesPageResponse.builder()
                        .courses(new ArrayList<>())
                        .currentPage(page)
                        .pageSize(size)
                        .totalElements(0)
                        .totalPages(0)
                        .hasNext(false)
                        .hasPrevious(false)
                        .build();
            }

            List<CourseWithSlots> allCoursesList = allCourses.entrySet().parallelStream()
                    .map(entry -> {
                        try {
                            String courseIdStr = (String) entry.getKey();
                            String courseDetailJson = (String) entry.getValue();

                            CoursesDetail detail = objectMapper.readValue(courseDetailJson, CoursesDetail.class);
                            Integer courseId = Integer.valueOf(courseIdStr);
                            Integer availableSlots = getAvailableSlots(courseId);

                            return CourseWithSlots.builder()
                                    .courseId(detail.getCourseId())
                                    .courseName(detail.getCourseName())
                                    .availableSlots(availableSlots)
                                    .totalSlots(30)
                                    .enrolledCount(30 - availableSlots)
                                    .build();
                        } catch (Exception e) {
                            log.error("Failed to parse course detail: {}", e.getMessage());
                            return null;
                        }
                    })
                    .filter(course -> course != null)
                    .collect(Collectors.toList());

            int totalElements = allCoursesList.size();
            int totalPages = (int) Math.ceil((double) totalElements / size);
            int startIndex = page * size;
            int endIndex = Math.min(startIndex + size, totalElements);

            List<CourseWithSlots> pageContent = startIndex < totalElements ?
                    allCoursesList.subList(startIndex, endIndex) : new ArrayList<>();

            return CoursesPageResponse.builder()
                    .courses(pageContent)
                    .currentPage(page)
                    .pageSize(size)
                    .totalElements(totalElements)
                    .totalPages(totalPages)
                    .hasNext(page < totalPages - 1)
                    .hasPrevious(page > 0)
                    .build();

        } catch (Exception e) {
            log.error("Failed to get paginated courses: {}", e.getMessage(), e);
            return CoursesPageResponse.builder()
                    .courses(new ArrayList<>())
                    .currentPage(page)
                    .pageSize(size)
                    .totalElements(0)
                    .totalPages(0)
                    .hasNext(false)
                    .hasPrevious(false)
                    .build();
        }
    }

    private Integer getAvailableSlots(Integer courseId) {
        try {
            String slotKey = "course:slot:" + courseId;
            Object value = redisTemplate.opsForValue().get(slotKey);
            if (value instanceof String) {
                return Integer.valueOf((String) value);
            } else if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            return 30;
        } catch (Exception e) {
            log.error("Error getting available slots for course {}: {}", courseId, e.getMessage());
            return 30;
        }
    }
}
