package org.example.tears.Enums;

// حالة دورة التسعير الواحدة (إرسال القطع من الفني -> تسعير -> عودة للفني)
public enum PricingCycleStatus {
    SENT,        // أُرسلت القطع لموظف التسعير
    IN_PROGRESS, // بدأ موظف التسعير التسعير
    PRICED       // انتهى التسعير وعاد الطلب لموظف الصيانة
}
