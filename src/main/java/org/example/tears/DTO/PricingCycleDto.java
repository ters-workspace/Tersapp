package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.PricingCycleStatus;

import java.time.LocalDateTime;

@Data
public class PricingCycleDto {
    private Integer id;
    private Integer cycleNumber;
    private PricingCycleStatus status;
    private Integer technicianId;
    private Integer pricingEmployeeId;
    private LocalDateTime sentAt;
    private LocalDateTime startedAt;
    private LocalDateTime pricedAt;
}
