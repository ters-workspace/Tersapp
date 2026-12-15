package org.example.tears.DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PartDto {

        private String name;

        private String type;

        private Integer quantity;

        private Integer laborCost;

        @NotBlank(message = "ملاحظة القطعة مطلوبة")
        @Size(min = 10, max = 250,
                message = "يجب أن تكون ملاحظة القطعة من 10 إلى 250 حرف")
        private String notes;

        // سعر الوحدة: يحدده موظف التسعير، ويستطيع موظف الصيانة تعديله أثناء مراجعة
        // القطع بعد التسعير (حالة REPORT_WRITING) وقبل موافقة العميل. اختياري.
        private Integer finalPrice;
}