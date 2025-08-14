package com.database.courses_registry.dto;

import com.database.courses_registry.model.RegistrationStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RegistrationBatchStatus {
    private Integer courseId;
    private RegistrationStatus status;

}
