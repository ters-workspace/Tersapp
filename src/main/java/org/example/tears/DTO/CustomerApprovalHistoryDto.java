package org.example.tears.DTO;

import lombok.Data;

import java.util.List;

@Data
public class CustomerApprovalHistoryDto {
    private Integer requestId;
    private List<PartApprovalReportDto> reports;      // كل الإصدارات المرسلة بقراراتها
    private List<PartDecisionHistoryDto> decisionLog; // تسلسل القرارات والسداد
    private List<PartPaymentHistoryDto> payments;     // كل محاولات الدفع
}
