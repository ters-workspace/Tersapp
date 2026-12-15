package org.example.tears.DTO;

import lombok.Data;

@Data
public class PartReportDto {

        private Integer partId;

        private String name;

        private String type;

        private Integer quantity;

        private Integer finalPrice;   // سعر الوحدة

        private Integer totalPrice;   // سعر الوحدة × العدد

        private Integer laborCost;

        private Boolean priced = false;

        private String notes;

        // قطعة عمل مدفوعة: معتمدة ومسددة ومقفلة عن التعديل
        private Boolean paid;

        // مدفوعة أو ضمن عملية دفع قائمة: لا تُعدّل ولا تُحذف ولا يُعاد تسعيرها
        private Boolean locked;

}
