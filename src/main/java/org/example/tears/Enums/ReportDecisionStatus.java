package org.example.tears.Enums;

// ملخص قرارات العميل على قطع إصدار تقرير
public enum ReportDecisionStatus {
    AWAITING_DECISION,   // لم يُتخذ أي قرار بعد
    PARTIALLY_DECIDED,   // بعض القطع بلا قرار
    ALL_APPROVED,
    ALL_REJECTED,
    MIXED                // كل القطع مقرَّرة: بعضها معتمد وبعضها مرفوض
}
