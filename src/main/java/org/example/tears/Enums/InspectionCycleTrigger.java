package org.example.tears.Enums;

/** سبب بدء دورة الفحص. */
public enum InspectionCycleTrigger {
    INITIAL,     // الفحص الأول بعد استلام السيارة
    TEST_FAILED  // ظهرت مشاكل في «قيد الاختبار» فرجع الطلب إلى «جاري الفحص»
}
