package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Enums.CouponWithdrawalStatus;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CouponWithdrawalDto {
    private Integer id;
    private Integer customerId;
    // للإدارة فقط (null في ردود العميل)
    private String customerName;
    private int amount;
    private double amountSar;
    private CouponWithdrawalStatus status;
    // الآيبان كاملًا للإدارة فقط (لتنفيذ التحويل)، وnull في ردود العميل
    private String iban;
    // آخر 4 أرقام فقط
    private String ibanLast4;
    private String customerNote;
    private String adminNote;
    private String payoutReference;
    private LocalDateTime createdAt;
    private LocalDateTime processedAt;
}
