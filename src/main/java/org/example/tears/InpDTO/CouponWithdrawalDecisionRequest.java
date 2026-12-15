package org.example.tears.InpDTO;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** قرار الإدارة على طلب سحب: مرجع التحويل عند الدفع، أو سبب الرفض. */
@Data
public class CouponWithdrawalDecisionRequest {
    @Size(max = 100, message = "مرجع التحويل طويل جدًا")
    private String payoutReference;

    @Size(max = 500, message = "الملاحظة طويلة جدًا")
    private String note;
}
