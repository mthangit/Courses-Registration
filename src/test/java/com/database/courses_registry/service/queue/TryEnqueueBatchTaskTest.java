package com.database.courses_registry.service.queue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TryEnqueueBatchTaskTest {

    @Mock
    private Executor taskExecutor;

    private CourseQueueManager courseQueueManager;

    @BeforeEach
    void setUp() {
        courseQueueManager = new CourseQueueManager(taskExecutor);
    }

    @Test
    void testTryEnqueueBatchTask_Success() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2, 3);
        Integer studentId = 100;
        Runnable task = () -> System.out.println("Batch task");
        int capacity = 10;

        // When
        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);

        // Then
        assertTrue(result);
        assertEquals(1, courseQueueManager.getTotalQueuedTasks());
        verify(taskExecutor).execute(any());
    }

    @Test
    void testTryEnqueueBatchTask_SelectsSmallestQueue() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2, 3);
        int capacity = 10;

        // Pre-fill queue for course 1 with 2 tasks
        courseQueueManager.tryEnqueueTask(1, () -> {}, capacity);
        courseQueueManager.tryEnqueueTask(1, () -> {}, capacity);

        // Pre-fill queue for course 2 with 1 task
        courseQueueManager.tryEnqueueTask(2, () -> {}, capacity);

        // Course 3 has no tasks (size 0)

        // When - enqueue batch task
        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, 100, () -> {}, capacity);

        // Then
        assertTrue(result);
        assertEquals(4, courseQueueManager.getTotalQueuedTasks()); // 2 + 1 + 1 = 4
    }

    @Test
    void testTryEnqueueBatchTask_AllQueuesEmpty() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2, 3, 4);
        Integer studentId = 100;
        Runnable task = () -> {};
        int capacity = 10;

        // When - all queues are empty, should select first course
        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);

        // Then
        assertTrue(result);
        assertEquals(1, courseQueueManager.getTotalQueuedTasks());
        verify(taskExecutor).execute(any());
    }

    @Test
    void testTryEnqueueBatchTask_SmallestQueueFull() {
        List<Integer> courseIds = Arrays.asList(1, 2, 3);
        int capacity = 3;

        courseQueueManager.tryEnqueueTask(3, () -> {}, capacity);
        courseQueueManager.tryEnqueueTask(3, () -> {}, capacity);

        courseQueueManager.tryEnqueueTask(1, () -> {}, capacity);
        courseQueueManager.tryEnqueueTask(1, () -> {}, capacity);

        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, 100, () -> {}, capacity);

        assertTrue(result);
        assertEquals(5, courseQueueManager.getTotalQueuedTasks());
    }

    @Test
    void testTryEnqueueBatchTask_AllQueuesFull() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2);
        int capacity = 1;

        // Fill all queues
        courseQueueManager.tryEnqueueTask(1, () -> {}, capacity);
        courseQueueManager.tryEnqueueTask(2, () -> {}, capacity);

        // When - try to enqueue batch task when all queues are full
        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, 100, () -> {}, capacity);

        // Then - should fail
        assertFalse(result);
        assertEquals(2, courseQueueManager.getTotalQueuedTasks());
    }

    @Test
    void testTryEnqueueBatchTask_SingleCourse() {
        // Given
        List<Integer> courseIds = Arrays.asList(1);
        Integer studentId = 100;
        Runnable task = () -> {};
        int capacity = 10;

        // When
        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);

        // Then
        assertTrue(result);
        assertEquals(1, courseQueueManager.getTotalQueuedTasks());
        verify(taskExecutor).execute(any());
    }

    @Test
    void testTryEnqueueBatchTask_WithNullStudentId() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2, 3);
        Integer studentId = null;
        Runnable task = () -> {};
        int capacity = 10;

        // When
        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);

        // Then - should still work as studentId is not used in the logic
        assertTrue(result);
        assertEquals(1, courseQueueManager.getTotalQueuedTasks());
        verify(taskExecutor).execute(any());
    }

    @Test
    void testTryEnqueueBatchTask_WithNullCourseIds() {
        // Given
        List<Integer> courseIds = null;
        Integer studentId = 100;
        Runnable task = () -> {};
        int capacity = 10;

        // When & Then
        assertThrows(NullPointerException.class, () -> {
            courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);
        });
    }

    @Test
    void testTryEnqueueBatchTask_WithEmptyCourseIds() {
        // Given
        List<Integer> courseIds = Collections.emptyList();
        Integer studentId = 100;
        Runnable task = () -> {};
        int capacity = 10;

        // When & Then
        assertThrows(Exception.class, () -> {
            courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);
        });
    }

    @Test
    void testTryEnqueueBatchTask_ExecutorRejection() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2, 3);
        Integer studentId = 100;
        Runnable task = () -> {};
        int capacity = 10;

        doThrow(new RejectedExecutionException("Executor rejected"))
            .when(taskExecutor).execute(any());

        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);

        assertTrue(result);
        assertEquals(1, courseQueueManager.getTotalQueuedTasks());
        verify(taskExecutor).execute(any());
    }

    @Test
    void testTryEnqueueBatchTask_LoadBalancing() {
        List<Integer> courseIds = Arrays.asList(1, 2, 3, 4, 5);
        int capacity = 10;

        for (int i = 0; i < 5; i++) {
            courseQueueManager.tryEnqueueTask(1, () -> {}, capacity);
        }

        for (int i = 0; i < 3; i++) {
            courseQueueManager.tryEnqueueTask(2, () -> {}, capacity);
        }

        courseQueueManager.tryEnqueueTask(3, () -> {}, capacity);

        for (int i = 0; i < 4; i++) {
            courseQueueManager.tryEnqueueTask(4, () -> {}, capacity);
        }

        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, 100, () -> {}, capacity);

        assertTrue(result);
        assertEquals(14, courseQueueManager.getTotalQueuedTasks()); // 5 + 3 + 1 + 4 + 1 = 14
    }

    @Test
    void testTryEnqueueBatchTask_MultipleBatchTasks() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2, 3);
        int capacity = 10;

        // When - enqueue multiple batch tasks
        boolean result1 = courseQueueManager.tryEnqueueBatchTask(courseIds, 100, () -> {}, capacity);
        boolean result2 = courseQueueManager.tryEnqueueBatchTask(courseIds, 101, () -> {}, capacity);
        boolean result3 = courseQueueManager.tryEnqueueBatchTask(courseIds, 102, () -> {}, capacity);

        // Then
        assertTrue(result1);
        assertTrue(result2);
        assertTrue(result3);
        assertEquals(3, courseQueueManager.getTotalQueuedTasks());
        verify(taskExecutor, times(3)).execute(any());
    }

    @Test
    void testTryEnqueueBatchTask_AfterShutdown() {
        // Given
        List<Integer> courseIds = Arrays.asList(1, 2, 3);
        Integer studentId = 100;
        Runnable task = () -> {};
        int capacity = 10;

        // When
        courseQueueManager.shutdown();
        boolean result = courseQueueManager.tryEnqueueBatchTask(courseIds, studentId, task, capacity);

        // Then - task can still be enqueued but no processor starts
        assertTrue(result);
        assertEquals(1, courseQueueManager.getTotalQueuedTasks());
        verify(taskExecutor, never()).execute(any());
    }
}
