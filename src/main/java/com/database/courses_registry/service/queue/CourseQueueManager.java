package com.database.courses_registry.service.queue;

import io.micrometer.observation.annotation.Observed;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Component
public class CourseQueueManager {
    private final Map<Integer, BlockingQueue<Runnable>> courseQueues = new ConcurrentHashMap<>();
    private final Set<Integer> runningCourses = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    private static final int BATCH_SIZE = 20;
    private static final long POLL_TIMEOUT_MS = 1000; // 1 second timeout

    @Qualifier("taskExecutor")
    private final Executor taskExecutor;

    public CourseQueueManager(@Qualifier("taskExecutor") Executor taskExecutor) {
        this.taskExecutor = taskExecutor;
    }

    private BlockingQueue<Runnable> getOrCreateQueue(Integer courseId, int capacity) {
        return courseQueues.computeIfAbsent(courseId, ignored -> new ArrayBlockingQueue<>(capacity));
    }

    private int getQueueSize(Integer courseId) {
        BlockingQueue<Runnable> queue = courseQueues.get(courseId);
        if (queue == null) {
            return 0;
        }
        return queue.size();
    }

    private Integer getRepresentativeCourseId(List<Integer> courseIds) {
        return courseIds.stream()
                .min(Comparator.comparing(this::getQueueSize))
                .orElse(courseIds.getFirst());
    }

    @Observed(name = "tryEnqueueBatchTask")
    public boolean tryEnqueueBatchTask(List<Integer> courseIds, Integer studentId,
                                            Runnable task, int capacity) {
        Integer courseId = getRepresentativeCourseId(courseIds);

        Runnable contextAwareTask = new ContextAwareRunnable(task);
        BlockingQueue<Runnable> queue = getOrCreateQueue(courseId, capacity);
        boolean added = queue.offer(contextAwareTask);

        if (!added) {
            log.debug("Queue for course {} is full", courseId);
            return false;
        }
        startQueueProcessor(courseId);
        return true;
    }


    @Observed(name = "tryEnqueueTask")
    public boolean tryEnqueueTask(Integer courseId, Runnable task, int capacity) {
        Runnable contextAwareTask = new ContextAwareRunnable(task);
        BlockingQueue<Runnable> queue = getOrCreateQueue(courseId, capacity);
        boolean added = queue.offer(contextAwareTask);

        if (!added) {
            log.debug("Queue for course {} is full", courseId);
            return false;
        }
        startQueueProcessor(courseId);
        return true;
    }

    private void startQueueProcessor(Integer courseId) {
        if (shuttingDown.get()) {
            return;
        }
        if (runningCourses.add(courseId)) {
            try {
                taskExecutor.execute(() -> processQueueBatch(courseId));
            } catch (RejectedExecutionException e) {
                log.error("Failed to start queue processor for course {}: {}", courseId, e.getMessage());
                runningCourses.remove(courseId);
            }
        } else {
            log.warn("Queue processor for course {} is already running", courseId);
        }
    }

    public int getTotalQueuedTasks() {
        return courseQueues.values().stream()
                .mapToInt(BlockingQueue::size)
                .sum();
    }


    private void processQueueBatch(Integer courseId) {
        BlockingQueue<Runnable> queue = courseQueues.get(courseId);

        if (queue == null) {
            log.warn("No queue found for course {}", courseId);
            runningCourses.remove(courseId);
            return;
        }

        try {
            while (!shuttingDown.get()) {
                List<Runnable> batch = new ArrayList<>(BATCH_SIZE);
                int drained = queue.drainTo(batch, BATCH_SIZE);

                if (drained == 0) {
                    Runnable task = queue.poll(POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                    if (task != null) {
                        batch.add(task);
                        queue.drainTo(batch, BATCH_SIZE - 1);
                    } else {
                        break;
                    }
                }

                for (Runnable task : batch) {
                    try {
                        log.debug("Executing task for course {}: {}", courseId, task.toString());
                        task.run();
                    } catch (Exception e) {
                        log.error("Error executing task for course {}: {}", courseId, e.getMessage(), e);
                    }
                }

                log.debug("Processed batch of {} tasks for course {}", batch.size(), courseId);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("Queue processor for course {} interrupted", courseId);
        } catch (Exception e) {
            log.error("Unexpected error while processing queue for course {}: {}", courseId, e.getMessage(), e);
        } finally {
            runningCourses.remove(courseId);

            if (!shuttingDown.get() && !queue.isEmpty()) {
                log.info("Queue for course {} still has {} tasks remaining, restarting processor",
                        courseId, queue.size());
                startQueueProcessor(courseId);
            } else {
                log.info("Queue for course {} is empty, stopping processor", courseId);
            }
        }
    }



//    private void processQueue(Integer courseId) {
//        BlockingQueue<Runnable> queue = courseQueues.get(courseId);
//
//        if (queue == null) {
//            log.warn("No queue found for course {}", courseId);
//            runningCourses.remove(courseId);
//            return;
//        }
//
//        try {
//            while (true) {
//                Runnable task = queue.take();
//                try {
//                    task.run();
//                } catch (Exception e) {
//                    log.error("Error executing task for course " + courseId + ": " + e.getMessage());
//                }
//            }
//        } catch (InterruptedException e) {
//            Thread.currentThread().interrupt();
//            throw new RuntimeException("Queue processing interrupted for course " + courseId, e);
//        } catch (Exception e) {
//            log.error("Unexpected error while processing queue for course {}: {}", courseId, e.getMessage(), e);
//        } finally {
//            runningCourses.remove(courseId);
//            if (!queue.isEmpty()){
//                log.info("Queue for course {} still has {} tasks remaining, restarting processor", courseId, queue.size());
//                startQueueProcessor(courseId);
//            } else {
//                log.info("Queue for course {} is empty, stopping processor", courseId);
//                courseQueues.remove(courseId);
//            }
//        }
//    }

    public void shutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            log.info("CourseQueueManager is already shutting down");
            return;
        }

        log.info("Initiating shutdown of CourseQueueManager. Active courses: {}", runningCourses.size());
        runningCourses.clear();

        log.info("CourseQueueManager shutdown complete. Remaining tasks: {}", getTotalQueuedTasks());
    }

    public boolean isHealthy() {
        return !shuttingDown.get();
    }

}
