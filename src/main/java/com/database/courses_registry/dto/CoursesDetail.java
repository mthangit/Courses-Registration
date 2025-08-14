package com.database.courses_registry.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class CoursesDetail {
    private Integer courseId;
    private String courseName;
}
