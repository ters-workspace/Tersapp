package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.PartDecision;
import org.example.tears.Enums.PartPaymentStatus;

import java.time.LocalDateTime;

// قطعة عمل كما يراها موظف الصيانة: قرار العميل وحالة السداد وجاهزيتها للإصلاح
@Data
public class TechnicianPartStatusDto {
    private Integer partId;            // قطعة العمل
    private String name;
    private String type;
    private Integer quantity;
    private Integer unitPrice;
    private Integer laborCost;
    private Integer lastReportVersion; // آخر إصدار مرسل يحتوي القطعة
    private PartDecision decision;
    private PartPaymentStatus paymentStatus;
    private LocalDateTime paidAt;
    private Boolean locked;            // مدفوعة أو قيد الدفع: لا تُعدّل
    private Boolean readyForRepair;
}
