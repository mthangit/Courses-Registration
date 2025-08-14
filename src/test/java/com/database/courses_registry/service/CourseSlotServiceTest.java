package com.database.courses_registry.service;

import com.database.courses_registry.service.slot.CourseSlotService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.*;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseSlotServiceTest {

    @InjectMocks
    private CourseSlotService courseSlotService;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private DefaultRedisScript<List> batchRegistrationScript;

    private final ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
    private final SetOperations<String, Object> setOperations = mock(SetOperations.class);
    private final HashOperations<String, String, Object> hashOperations = mock(HashOperations.class);
    private final BoundValueOperations<String, Object> boundValueOps = mock(BoundValueOperations.class);

    @Test
    void getCourseSlotKey_ShouldReturnCorrectKey() {
        Integer courseId = 123;
        String result = courseSlotService.getCourseSlotKey(courseId);

        assertEquals("course:slot:123", result);
    }

    @Test
    void getCoursesRegisteredKey_ShouldReturnCorrectKey() {
            
        Integer courseId = 456;
        String result = courseSlotService.getCoursesRegisteredKey(courseId);
        assertEquals("course:registered:456", result);
    }

    @Test
    void getAvailableSlots_WhenSlotExists_ShouldReturnSlotCount() {
            
        Integer courseId = 1;
        String slotKey = "course:slot:1";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(slotKey)).thenReturn("25");

        Integer result = courseSlotService.getAvailableSlots(courseId);
        assertEquals(25, result);
    }

    @Test
    void getAvailableSlots_WhenSlotDoesNotExist_ShouldReturnZero() {
            
        Integer courseId = 1;
        String slotKey = "course:slot:1";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForValue().get(slotKey)).thenReturn(null);

        Integer result = courseSlotService.getAvailableSlots(courseId);
        assertEquals(0, result);
        verify(redisTemplate.opsForValue()).get(slotKey);
    }

    @Test
    void getAvailableSlots_WhenInvalidValue_ShouldReturnZero() {
            
        Integer courseId = 1;
        String slotKey = "course:slot:1";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForValue().get(slotKey)).thenReturn("invalid");

          
        Integer result = courseSlotService.getAvailableSlots(courseId);

            
        assertEquals(0, result);
        verify(redisTemplate.opsForValue()).get(slotKey);
    }

    @Test
    void setAvailableSlots_ShouldSetSlotCount() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        Integer courseId = 1;
        Integer slots = 30;
        String slotKey = "course:slot:1";
        courseSlotService.setAvailableSlots(courseId, slots);

        verify(redisTemplate.opsForValue()).set(slotKey, "30");
    }

    @Test
    void incrementSlots_ShouldIncrementSlotCount() {

        Integer courseId = 1;
        String slotKey = "course:slot:1";
        when(redisTemplate.boundValueOps(slotKey)).thenReturn(boundValueOps);
        courseSlotService.incrementSlots(courseId);
        verify(redisTemplate).boundValueOps(slotKey);
        verify(boundValueOps).increment(1);
    }

    @Test
    void removeRegisteredStudent_ShouldRemoveStudentFromSet() {
        Integer courseId = 1;
        Integer studentId = 100;
        String registeredKey = "course:registered:1";
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        courseSlotService.removeRegisteredStudent(courseId, studentId);
        verify(redisTemplate.opsForSet()).remove(registeredKey, "100");
    }
    

    @Test
    void courseRegistrationResult_ConstructorAndGetters_ShouldWorkCorrectly() {
            
        Integer status = 1;
        String message = "REGISTERED";
        Integer remainingSlots = 29;

        CourseSlotService.CourseRegistrationResult result =
            new CourseSlotService.CourseRegistrationResult(status, message, remainingSlots);
        
        assertEquals(status, result.getStatus());
        assertEquals(message, result.getMessage());
        assertEquals(remainingSlots, result.getRemainingSlots());
    }

    @Test
    void courseRegistrationResult_WithNullRemainingSlots_ShouldWorkCorrectly() {
            
        Integer status = 0;
        String message = "NO_SLOTS_AVAILABLE";

          
        CourseSlotService.CourseRegistrationResult result =
            new CourseSlotService.CourseRegistrationResult(status, message, null);

            
        assertEquals(status, result.getStatus());
        assertEquals(message, result.getMessage());
        assertNull(result.getRemainingSlots());
    }

    @Test
    void testRegisterCoursesBatchAtomic_WhenCourseIdsIsNull_ShouldReturnEmptyList() {
        // Arrange
        Integer studentId = 100;
        List<Integer> courseIds = null;

        // Act
        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        // Assert
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    void testRegisterCoursesBatchAtomic_WhenCourseIdsIsEmpty_ShouldReturnEmptyList() {
        // Arrange
        Integer studentId = 100;
        List<Integer> courseIds = new ArrayList<>();

        // Act
        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        // Assert
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    void testRegisterCoursesBatchAtomic_Success() {
        Integer studentId = 100;
        List<Integer> courseIds = Arrays.asList(1, 2);

        List<String> keys = new ArrayList<>();
        Object[] args = {"100", "2", "1", "2"};

        List<List<Object>> scriptResult = Arrays.asList(
                Arrays.asList(1L, 1L, "REGISTERED", 5L),
                Arrays.asList(2L, 1L, "REGISTERED", 3L)
        );

        when(redisTemplate.execute(batchRegistrationScript, keys, args))
                .thenReturn(scriptResult);

        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        assertEquals(2, results.size());

        CourseSlotService.CourseRegistrationBatchResult result1 = results.get(0);
        assertTrue(result1.isSuccess());
        assertEquals(1, result1.getCourseId());
        assertEquals("REGISTERED", result1.getMessage());
        assertEquals(5, result1.getRemainingSlots());

        CourseSlotService.CourseRegistrationBatchResult result2 = results.get(1);
        assertTrue(result2.isSuccess());
        assertEquals(2, result2.getCourseId());
        assertEquals("REGISTERED", result2.getMessage());
        assertEquals(3, result2.getRemainingSlots());
        verify(redisTemplate).execute(batchRegistrationScript, keys, args);
    }

    @Test
    void testRegisterCoursesBatchAtomic_WhenScriptReturnsNull_ShouldReturnErrorResults() {
        Integer studentId = 100;
        List<Integer> courseIds = Arrays.asList(1, 2);

        List<String> keys = new ArrayList<>();
        Object[] args = {"100", "2", "1", "2"};

        when(redisTemplate.execute(batchRegistrationScript, keys, args))
                .thenReturn(null);

        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        assertEquals(2, results.size());
        results.forEach(result -> {
            assertFalse(result.isSuccess());
            assertEquals("MISSING_RESULT", result.getMessage());
            assertNull(result.getRemainingSlots());
        });
    }

    @Test
    void testRegisterCoursesBatchAtomic_WhenExceptionThrown_ShouldReturnErrorResults() {
        Integer studentId = 100;
        List<Integer> courseIds = Arrays.asList(1, 2);

        List<String> keys = new ArrayList<>();
        Object[] args = {"100", "2", "1", "2"};

        when(redisTemplate.execute(batchRegistrationScript, keys, args))
                .thenThrow(new RuntimeException("Redis error"));

        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        assertEquals(2, results.size());
        results.forEach(result -> {
            assertFalse(result.isSuccess());
            assertEquals("BATCH_PROCESSING_ERROR", result.getMessage());
            assertNull(result.getRemainingSlots());
        });
    }

    @Test
    void testRegisterCoursesBatchAtomic_WhenScriptReturnsInvalidFormat_ShouldHandleGracefully() {
        Integer studentId = 100;
        List<Integer> courseIds = Arrays.asList(1, 2);

        List<String> keys = new ArrayList<>();
        Object[] args = {"100", "2", "1", "2"};

        List<Object> scriptResult = Arrays.asList(
                "invalid_result",
                Arrays.asList(2L, 1L)
        );

        when(redisTemplate.execute(batchRegistrationScript, keys, args))
                .thenReturn(scriptResult);

        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        assertEquals(2, results.size());
        CourseSlotService.CourseRegistrationBatchResult result1 = results.get(0);
        assertEquals("INVALID_RESULT_FORMAT", result1.getMessage());

        CourseSlotService.CourseRegistrationBatchResult result2 = results.get(1);
        assertEquals("INVALID_RESULT_FORMAT", result2.getMessage());
    }

    @Test
    void testRegisterCoursesBatchAtomic_WhenScriptReturnsLessResults_ShouldFillMissingWithErrors() {
        Integer studentId = 100;
        List<Integer> courseIds = Arrays.asList(1, 2, 3);

        List<String> keys = new ArrayList<>();
        Object[] args = {"100", "3", "1", "2", "3"};

        List<List<Object>> scriptResult = Arrays.asList(
                Arrays.asList(1L, 1L, "REGISTERED", 5L),
                Arrays.asList(2L, 0L, "NO_SLOTS_AVAILABLE", 0L)
        );

        when(redisTemplate.execute(batchRegistrationScript, keys, args))
                .thenReturn(scriptResult);
        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        assertEquals(3, results.size());

        assertTrue(results.get(0).isSuccess());
        assertTrue(results.get(1).isNoSlots());
        assertEquals("MISSING_RESULT", results.get(2).getMessage());
        assertEquals(3, results.get(2).getCourseId());
    }

    @Test
    void testRegisterCoursesBatchAtomic_WhenScriptReturnsStringNumbers_ShouldParseCorrectly() {
        Integer studentId = 100;
        List<Integer> courseIds = Arrays.asList(1, 2);

        List<String> keys = new ArrayList<>();
        Object[] args = {"100", "2", "1", "2"};

        List<List<Object>> scriptResult = Arrays.asList(
                Arrays.asList("1", "1", "REGISTERED", "5"),
                Arrays.asList("2", "2", "ALREADY_REGISTERED", "3")
        );

        when(redisTemplate.execute(batchRegistrationScript, keys, args))
                .thenReturn(scriptResult);

        List<CourseSlotService.CourseRegistrationBatchResult> results =
                courseSlotService.registerCoursesBatchAtomic(courseIds, studentId);

        assertEquals(2, results.size());

        CourseSlotService.CourseRegistrationBatchResult result1 = results.get(0);
        assertTrue(result1.isSuccess());
        assertEquals(1, result1.getCourseId());
        assertEquals(5, result1.getRemainingSlots());

        CourseSlotService.CourseRegistrationBatchResult result2 = results.get(1);
        assertTrue(result2.isAlreadyRegistered());
        assertEquals(2, result2.getCourseId());
        assertEquals(3, result2.getRemainingSlots());
    }}
