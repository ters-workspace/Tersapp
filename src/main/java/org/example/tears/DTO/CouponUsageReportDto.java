package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Enums.CouponStage;

import java.time.LocalDateTime;

/** استخدام كوبون مرتبط برقم الطلب (KAN-137) لتقارير الإدارة. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CouponUsageReportDto {
    private Integer id;
    private String couponCode;
    private Integer customerId;
    private String customerName;
    private Integer requestId;
    private String orderNumber;
    private CouponStage paymentStage;
    private Double discountAmount;
    private Double paidAmount;
    private String paymentRef;
    private LocalDateTime usedAt;
}
