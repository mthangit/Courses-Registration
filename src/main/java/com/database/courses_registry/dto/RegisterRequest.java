package com.database.courses_registry.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class RegisterRequest {
    private Integer studentId;
    private List<Integer> courseIds;
}
