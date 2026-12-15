package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.PaymentItemStatus;
import org.example.tears.Enums.PaymentMethod;
import org.example.tears.Enums.PaymentStatus;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PartPaymentHistoryDto {
    private Integer paymentIntentId;
    private PaymentStatus status;
    private PaymentMethod method;
    private Integer reportId;
    private Integer reportVersion;
    private Integer pricingCycleNumber;
    private Double amount;
    private Double couponDiscount;
    private LocalDateTime createdAt;
    private LocalDateTime paidAt;
    private Boolean legacyFullReportPayment;  // دفع كامل للتقرير قبل الدفع لكل قطعة
    private List<Item> parts;

    @Data
    public static class Item {
        private Integer partId;
        private Integer sourcePartId;
        private String name;
        private Double lineAmount;
        private PaymentItemStatus status;
    }
}
