package org.example.tears.Enums;

/** سبب انتهاء دورة الإصلاح. */
public enum RepairCycleEndReason {
    MOVED_TO_TESTING, // انتهى الإصلاح وانتقل الطلب إلى «قيد الاختبار»
    NEW_PARTS         // أُضيفت قطع جديدة أثناء الإصلاح فبدأت دورة قطع جديدة
}
