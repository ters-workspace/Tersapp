package org.example.tears.DTO;

import lombok.Data;

// ملخص ما قبل الإرسال للمسعّر (شاشة "الملخص")
@Data
public class PartsSummaryDto {

    // وصف المشكلة (الملاحظة العامة)
    private String problemDescription;

    // موظف التسعير المختار
    private Integer pricingEmployeeId;
    private String pricingEmployeeName;
    private String pricingEmployeePhone;

    // عدد السطور (القطع المسجلة)
    private int partsCount;

    // مجموع الكميات
    private int totalQuantity;

    // مجموع الأجور (مرة لكل سطر)
    private int totalLabor;

    // هل يقدر الفني يضغط "إرسال القطع للمسعّر"
    private boolean canSend;

    // «ملخص التقرير»: مجموع القطع، والمجموع شامل 15% ضريبة (يكتمل بعد التسعير)
    private Double totalPartsPrice;
    private Double discountAmount;
    private Double vatAmount;
    private Double totalWithVat;
}
