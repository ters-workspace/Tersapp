package org.example.tears.DTO;

import lombok.Data;

@Data
public class CustomerReportPartDto {

    private Integer partId;

    private String name;

    private String type;

    private Integer quantity;

    private Integer finalPrice;

    private Integer laborCost;

    private Double total;

    // قرار العميل وحالة السداد لكل قطعة (منفصلتان)
    private Integer sourcePartId;
    private org.example.tears.Enums.PartDecision decision;
    private org.example.tears.Enums.PartPaymentStatus paymentStatus;
    private Boolean decisionRequired;
    private Boolean canChangeDecision;

}
