package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.PricingStatus;

import java.util.List;

@Data
public class PartsDetailsDto {

    private List<RequestNoteDTO> notes;

    private List<PartReportDto> parts;
    private PricingStatus pricingStatus;

    private Integer totalParts;       // مجموع عدد القطع

    private Integer totalLabor;       // مجموع الأجور

    private Integer totalPartsPrice;  // مجموع أسعار القطع

    private Integer grandTotal;       // القطع + الأجور

    private Boolean priced = false;

    // «ملخص التقرير»: الخصم (كوبون الطلب) والضريبة 15% والمجموع شامل الضريبة، بنفس حساب التقرير
    private Double discountAmount;
    private Double vatAmount;
    private Double totalWithVat;

}