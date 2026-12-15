package org.example.tears.DTO;

import lombok.Data;

import java.util.List;

// معاينة مبلغ الدفع للقطع المعتمدة غير المدفوعة فقط (يُحسب في الخادم)
@Data
public class PartPaymentPreviewDto {
    private Integer requestId;
    private Integer reportId;
    private Integer reportVersion;
    private List<PartApprovalItemDto> parts;
    private Double subtotal;          // قبل الخصم
    private Double discount;          // خصم كوبون الطلب لهذه الدفعة
    private Double vat;
    private Double total;             // بعد خصم كوبون الطلب + الضريبة
    private String couponCode;        // كوبون الدفع (اختياري)
    private Double couponDiscount;
    private Double payable;           // المبلغ الذي سيُدفع فعلًا
    private Integer payableHalalah;
}
