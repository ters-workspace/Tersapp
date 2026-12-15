package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.PartDecision;
import org.example.tears.Enums.PartPaymentStatus;

import java.time.LocalDateTime;

// قطعة داخل إصدار تقرير مع قرار العميل وحالة السداد (منفصلتان)
@Data
public class PartApprovalItemDto {
    private Integer partId;          // صف القطعة داخل التقرير (يُستخدم في إرسال القرار)
    private Integer sourcePartId;    // هوية القطعة عبر الإصدارات
    private String name;
    private String type;
    private Integer quantity;
    private Integer unitPrice;
    private Integer laborCost;
    private Double total;            // سعر الوحدة × الكمية + الأجور (قبل الخصم والضريبة)
    private PartDecision decision;   // null = بانتظار القرار
    private LocalDateTime decidedAt;
    private String decisionNote;
    private Boolean decisionCarriedFromPayment; // مدفوعة في إصدار سابق: القرار محفوظ ولا يُطلب مجددًا
    private PartPaymentStatus paymentStatus;
    private LocalDateTime paidAt;
    private Boolean decisionRequired;   // تحتاج قرارًا من العميل الآن
    private Boolean canChangeDecision;  // يمكن تغيير القرار (غير مدفوعة وليست قيد الدفع)
    private Boolean readyForRepair;     // معتمدة ومدفوعة
}
