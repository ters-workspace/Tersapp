package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** مستند في «إجراءات الطلب» لموظف التسعير: فاتورة الشراء، تقرير الموافقة، تقرير التسعير. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PricingDocumentDto {

    // PURCHASE_INVOICE | APPROVAL_REPORT | PRICING_REPORT
    private String type;

    private String title;

    private String fileName;

    // «مكتمل» عند توفر المستند
    private boolean completed;

    // مسار تنزيل/عرض المستند (null إذا لم يكتمل)
    private String downloadUrl;
}
