package com.database.courses_registry.service.queue;

import com.database.courses_registry.dto.RegistrationBatchStatus;
import com.database.courses_registry.model.RegistrationStatus;
import com.database.courses_registry.repository.RegistrationRepository;
import com.database.courses_registry.service.slot.CourseSlotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class CoursesRegistrationBatchTaskTest {

    private List<Integer> courseIds;
    private Integer studentId;
    private CoursesRegistrationBatchTask task;

    @Mock
    private CourseSlotService courseSlotService;

    @Mock
    private Consumer<List<RegistrationBatchStatus>> callback;

    @Mock
    private RegistrationRepository registrationRepository;

    @Mock
    private Executor asyncDbExecutor;

    @BeforeEach
    void setup() {
        courseIds = List.of(1, 2, 3);
        studentId = 123;
        task = new CoursesRegistrationBatchTask(
                courseIds,
                studentId,
                courseSlotService,
                callback,
                registrationRepository,
                asyncDbExecutor
        );
    }
    
    @Test
    void testConvertLuaBatchResultToStatus_Success() {
              
        CourseSlotService.CourseRegistrationBatchResult luaResult =
                new CourseSlotService.CourseRegistrationBatchResult(1, 1, "SUCCESS", 5);

        RegistrationBatchStatus result = task.convertLuaBatchResultToStatus(luaResult);

        assertEquals(1, result.getCourseId());
        assertEquals(RegistrationStatus.ENROLLED, result.getStatus());
    }

    @Test
    void testConvertLuaBatchResultToStatus_AlreadyRegistered() {
              
        CourseSlotService.CourseRegistrationBatchResult luaResult =
                new CourseSlotService.CourseRegistrationBatchResult(2, 1, "ALREADY_REGISTERED", 3);

        RegistrationBatchStatus result = task.convertLuaBatchResultToStatus(luaResult);
        assertEquals(1, result.getCourseId());
        assertEquals(RegistrationStatus.ALREADY_ENROLLED, result.getStatus());
    }

    @Test
    void testConvertLuaBatchResultToStatus_NoSlots() {
              
        CourseSlotService.CourseRegistrationBatchResult luaResult =
                new CourseSlotService.CourseRegistrationBatchResult(0, 2, "NO_SLOTS", 0);

              
        RegistrationBatchStatus result = task.convertLuaBatchResultToStatus(luaResult);

              
        assertEquals(2, result.getCourseId());
        assertEquals(RegistrationStatus.FULLED, result.getStatus());
    }

    @Test
    void testConvertLuaBatchResultToStatus_Failed() {
              
        CourseSlotService.CourseRegistrationBatchResult luaResult =
                new CourseSlotService.CourseRegistrationBatchResult(3, 3, "FAILED", null);

              
        RegistrationBatchStatus result = task.convertLuaBatchResultToStatus(luaResult);

              
        assertEquals(3, result.getCourseId());
        assertEquals(RegistrationStatus.FAILED, result.getStatus());
    }

    @Test
    void testGetSuccessfulCourseIds() {
              
        List<RegistrationBatchStatus> statuses = Arrays.asList(
                new RegistrationBatchStatus(1, RegistrationStatus.ENROLLED),
                new RegistrationBatchStatus(2, RegistrationStatus.FAILED),
                new RegistrationBatchStatus(3, RegistrationStatus.ENROLLED),
                new RegistrationBatchStatus(4, RegistrationStatus.FULLED)
        );

        List<Integer> result = task.getSuccessfulCourseIds(statuses);

        assertEquals(2, result.size());
        assertTrue(result.contains(1));
        assertTrue(result.contains(3));
        assertFalse(result.contains(2));
        assertFalse(result.contains(4));
    }

    @Test
    void testGetSuccessfulCourseIds_WhenNoSuccess_ShouldReturnEmptyList() {
              
        List<RegistrationBatchStatus> statuses = Arrays.asList(
                new RegistrationBatchStatus(1, RegistrationStatus.FAILED),
                new RegistrationBatchStatus(2, RegistrationStatus.FULLED)
        );

              
        List<Integer> result = task.getSuccessfulCourseIds(statuses);

              
        assertTrue(result.isEmpty());
    }

    @Test
    void testGetSuccessfulCourseIds_WhenAllSuccess_ShouldReturnAll() {
              
        List<RegistrationBatchStatus> statuses = Arrays.asList(
                new RegistrationBatchStatus(1, RegistrationStatus.ENROLLED),
                new RegistrationBatchStatus(2, RegistrationStatus.ENROLLED)
        );

              
        List<Integer> result = task.getSuccessfulCourseIds(statuses);

              
        assertEquals(2, result.size());
        assertTrue(result.contains(1));
        assertTrue(result.contains(2));
    }
    
    
    @Test
    void testCompensateFailedDatabaseOperation_ShouldCallIncrementAndRemove() {
              
        Integer courseId = 1;
        Integer studentId = 100;

        task.compensateFailedDatabaseOperation(studentId, courseId);
        verify(courseSlotService).incrementSlots(courseId);
        verify(courseSlotService).removeRegisteredStudent(courseId, studentId);
    }
}
