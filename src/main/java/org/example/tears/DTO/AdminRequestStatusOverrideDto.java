package org.example.tears.DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.example.tears.Enums.StaffRequestStatus;

@Data
public class AdminRequestStatusOverrideDto {
    @NotNull
    private StaffRequestStatus status;

    @NotBlank
    @Size(max = 1000)
    private String reason;
}
