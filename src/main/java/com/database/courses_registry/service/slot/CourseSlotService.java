package com.database.courses_registry.service.slot;

import com.database.courses_registry.CustomMetrics.TimedMetric;
import lombok.Data;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

@Component
@Slf4j
public class CourseSlotService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final DefaultRedisScript<List> courseRegistrationScript;
    private final DefaultRedisScript<List> batchRegistrationScript;
    private final DefaultRedisScript<Long> incrementScript;
    private final DefaultRedisScript<Long> decrementScript;

    public CourseSlotService(
            RedisTemplate<String, Object> redisTemplate,
            @Qualifier("courseRegistrationScript") DefaultRedisScript<List> courseRegistrationScript,
            @Qualifier("batchRegistrationScript") DefaultRedisScript<List> batchRegistrationScript,
            @Qualifier("incrementScript") DefaultRedisScript<Long> incrementScript,
            @Qualifier("decrementScript") DefaultRedisScript<Long> decrementScript) {
        this.redisTemplate = redisTemplate;
        this.courseRegistrationScript = courseRegistrationScript;
        this.batchRegistrationScript = batchRegistrationScript;
        this.incrementScript = incrementScript;
        this.decrementScript = decrementScript;
    }

    public String getCourseSlotKey(Integer courseId) {
        return "course:slot:" + courseId;
    }

    public String getCoursesRegisteredKey(Integer courseId) {
        return "course:registered:" + courseId;
    }

    public Integer getAvailableSlots(Integer courseId) {
        try {
            String key = getCourseSlotKey(courseId);
            Object value = redisTemplate.opsForValue().get(key);
            if (value instanceof String) {
                return Integer.valueOf((String) value);
            } else if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            return 0;
        } catch (Exception e) {
            log.error("Error getting available slots for course {}: {}", courseId, e.getMessage());
            return 0;
        }
    }

    public void setAvailableSlots(Integer courseId, Integer slots) {
        try {
            String key = getCourseSlotKey(courseId);
            redisTemplate.opsForValue().set(key, slots.toString());
        } catch (Exception e) {
            log.error("Error setting available slots for course {}: {}", courseId, e.getMessage());
        }
    }

    public void incrementSlots(Integer courseId) {
        try {
            String key = getCourseSlotKey(courseId);
            redisTemplate.boundValueOps(key).increment(1);
        } catch (Exception e) {
            log.error("Error incrementing slots for course {}: {}", courseId, e.getMessage());
        }
    }

    public void removeRegisteredStudent(Integer courseId, Integer studentId) {
        try {
            String key = getCoursesRegisteredKey(courseId);
            redisTemplate.opsForSet().remove(key, studentId.toString());
        } catch (Exception e) {
            log.error("Error removing registered student for course {}: {}", courseId, e.getMessage());
        }
    }

    public CourseRegistrationResult registerCourseAtomic(Integer courseId, Integer studentId) {
        try {
            List<String> keys = Arrays.asList(
                    getCourseSlotKey(courseId),
                    getCoursesRegisteredKey(courseId)
            );

            List<?> result = redisTemplate.execute(courseRegistrationScript, keys, studentId.toString(), "1");

            if (result != null && result.size() >= 2) {
                Object statusObj = result.get(0);
                Object messageObj = result.get(1);
                Object slotsObj = result.size() > 2 ? result.get(2) : null;

                Integer status = parseInteger(statusObj);
                String message = messageObj != null ? messageObj.toString() : "UNKNOWN_ERROR";
                Integer remainingSlots = parseInteger(slotsObj);

                return new CourseRegistrationResult(status, message, remainingSlots);
            }

            return new CourseRegistrationResult(0, "UNKNOWN_ERROR", null);
        } catch (Exception e) {
            log.error("Error during atomic course registration for course ID {} and student ID {}: {}",
                    courseId, studentId, e.getMessage(), e);
            return new CourseRegistrationResult(0, "UNKNOWN_ERROR", null);
        }
    }

    @TimedMetric
    public List<CourseRegistrationBatchResult> registerCoursesBatchAtomic(List<Integer> courseIds, Integer studentId) {
        if (courseIds == null || courseIds.isEmpty()) {
            return new ArrayList<>();
        }

        try {
            log.debug("Starting batch registration for student {} with {} courses",
                    studentId, courseIds.size());

            List<String> keys = new ArrayList<>();
            List<String> args = new ArrayList<>();
            args.add(studentId.toString());
            args.add(String.valueOf(courseIds.size()));
            courseIds.forEach(id -> args.add(id.toString()));

            Object luaResult = redisTemplate.execute(batchRegistrationScript, keys, args.toArray());

            List<CourseRegistrationBatchResult> results = parseBatchResult(luaResult, courseIds);

            log.debug("Completed batch registration for student {} with {} results",
                    studentId, results.size());

            return results;

        } catch (Exception e) {
            log.error("Error during batch course registration for student {}: {}", studentId, e.getMessage(), e);
            return createErrorResults(courseIds, "BATCH_PROCESSING_ERROR");
        }
    }

    private List<CourseRegistrationBatchResult> parseBatchResult(Object result, List<Integer> courseIds) {
        List<CourseRegistrationBatchResult> results = new ArrayList<>();

        if (result instanceof List<?> resultList) {
            for (int i = 0; i < resultList.size() && i < courseIds.size(); i++) {
                Object courseResult = resultList.get(i);
                if (courseResult instanceof List<?> courseData && courseData.size() >= 3) {
                    try {
                        Object courseIdObj = courseData.get(0);
                        Integer courseId = parseInteger(courseIdObj);
                        Object statusObj = courseData.get(1);
                        Object messageObj = courseData.get(2);
                        Object slotsObj = courseData.size() > 3 ? courseData.get(3) : null;

                        if (courseId == null) {
                            courseId = courseIds.get(i);
                            log.warn("Using fallback course ID from input list for index {}", i);
                        }

                        log.debug("Course registration result for course ID {}: {}", courseId, courseData);

                        Integer status = parseInteger(statusObj);
                        String message = messageObj != null ? messageObj.toString() : "UNKNOWN";
                        Integer remainingSlots = parseInteger(slotsObj);

                        results.add(new CourseRegistrationBatchResult(status, courseId, message, remainingSlots));
                    } catch (Exception e) {
                        log.warn("Error parsing batch result for course at index {}: {}", i, e.getMessage());
                        results.add(new CourseRegistrationBatchResult(0, courseIds.get(i) ,"PARSE_ERROR", null));
                    }
                } else {
                    results.add(new CourseRegistrationBatchResult(0, courseIds.get(i),"INVALID_RESULT_FORMAT", null));
                }
            }
        }

        while (results.size() < courseIds.size()) {
            int missingIndex = results.size();
            results.add(new CourseRegistrationBatchResult(0, courseIds.get(missingIndex) ,"MISSING_RESULT", null));
        }

        return results;
    }

    private List<CourseRegistrationBatchResult> createErrorResults(List<Integer> courseIds, String errorMessage) {
        return courseIds.stream()
                .map(id -> new CourseRegistrationBatchResult(0, id, errorMessage, null))
                .collect(Collectors.toList());
    }

    private Integer parseInteger(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Number) return ((Number) obj).intValue();
        if (obj instanceof String) {
            try {
                return Integer.valueOf((String) obj);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    @Data
    public static class CourseRegistrationResult {
        private final Integer status;
        private final String message;
        private final Integer remainingSlots;

        public CourseRegistrationResult(Integer status, String message, Integer remainingSlots) {
            this.status = status;
            this.message = message;
            this.remainingSlots = remainingSlots;
        }
        public boolean isSuccess() {
            return status != null && status == 1;
        }

        public boolean isNoSlots() {
            return status != null && status == 0;
        }

        public boolean isAlreadyRegistered() {
            return status != null && status == 2;
        }
    }

    @Data
    public static class CourseRegistrationBatchResult {
        private final Integer status;
        private final Integer courseId;
        private final String message;
        private final Integer remainingSlots;

        public CourseRegistrationBatchResult(Integer status, Integer courseId, String message, Integer remainingSlots) {
            this.status = status;
            this.courseId = courseId;
            this.message = message;
            this.remainingSlots = remainingSlots;
        }

        public boolean isSuccess() {
            return status != null && status == 1;
        }

        public boolean isNoSlots() {
            return status != null && status == 0;
        }

        public boolean isAlreadyRegistered() {
            return status != null && status == 2;
        }

    }


}