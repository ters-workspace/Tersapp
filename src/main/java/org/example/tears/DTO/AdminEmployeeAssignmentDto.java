package org.example.tears.DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminEmployeeAssignmentDto {
    @NotNull
    private Integer employeeId;

    @NotBlank
    @Size(max = 1000)
    private String reason;
}
