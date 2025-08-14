package com.database.courses_registry.dto;

import com.database.courses_registry.model.RegistrationStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class StudentCoursesResponse {
    private Integer studentId;
    private List<CourseRegistrationInfo> courses;
    private Integer totalCourses;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class CourseRegistrationInfo {
        private Integer courseId;
        private String courseName;
        private RegistrationStatus status;
    }
}
