package com.database.courses_registry.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWithSlots {
    private Integer courseId;
    private String courseName;
    private Integer totalSlots;
    private Integer availableSlots;
    private Integer enrolledCount;
    private LocalDateTime createdAt;
}
