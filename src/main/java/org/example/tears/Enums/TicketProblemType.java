package org.example.tears.Enums;

public enum TicketProblemType {

    UNCLEAR_DIAGNOSIS,       // تشخيص غير واضح

    MECHANICAL,              // أعطال ميكانيكية

    ELECTRICAL,              // أعطال كهربائية

    AC_COOLING,              // أعطال تكييف وتبريد

    TIRES_BRAKES,            // إطارات وفرامل

    PERIODIC_MAINTENANCE,    // احتياج صيانة دورية

    BODY_DAMAGE,             // أضرار هيكلية أو خارجية

    OTHER,                   // أخرى

    // تصنيفات تذاكر موظف الصيانة المعتمدة (أُضيفت دون حذف القيم السابقة)
    CUSTOMER_REAPPROVAL,     // إعادة طلب موافقة العميل
    CUSTOMER_UNREACHABLE,    // تعذر التواصل مع العميل
    STAGE_ROLLBACK,          // طلب الرجوع إلى مرحلة سابقة
    PARTS_REPRICING          // إعادة تسعير القطع
}