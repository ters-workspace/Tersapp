package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.PartChangeAction;
import org.example.tears.Enums.StaffRequestStatus;

import java.time.LocalDateTime;

// سطر من سجل تعديلات القطع
@Data
public class PartChangeDto {
    private Integer id;
    private Integer partId;
    private PartChangeAction action;
    private Integer changedBy;
    private String changedByRole;
    private StaffRequestStatus requestStatus;
    private Integer pricingCycleNumber;
    private String oldValue;
    private String newValue;
    private LocalDateTime changedAt;
}
