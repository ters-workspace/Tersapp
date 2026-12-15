package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.PartChangeAction;

import java.time.LocalDateTime;

// سجل قرار عميل أو سداد لقطعة (من request_part_change، لا يُحذف)
@Data
public class PartDecisionHistoryDto {
    private Integer partId;
    private PartChangeAction action;
    private String oldValue;
    private String newValue;
    private Integer pricingCycleNumber;
    private LocalDateTime at;
}
