package org.example.tears.DTO;

import lombok.Data;

/** قطعة معتمدة ومدفوعة ضمن مهمة الشراء (من نسخة التقرير المعتمد). */
@Data
public class PurchasePartDto {
    private Integer partId;      // معرّف نسخة القطعة في التقرير
    private Integer workingPartId;
    private String name;
    private String type;
    private Integer quantity;
    private String notes;
}
