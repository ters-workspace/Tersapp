package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.example.tears.Enums.CouponWithdrawalStatus;

import java.time.LocalDateTime;

/** طلب سحب رصيد كوبون التسويق (KAN-134). المبلغ يُحجز من الرصيد عند الطلب ويعود عند الرفض. */
@Entity
@Data
@NoArgsConstructor
@Table(name = "coupon_withdrawal_requests",
        indexes = @Index(name = "idx_coupon_withdrawal_customer", columnList = "customer_id, status"))
public class CouponWithdrawalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Customer customer;

    @Column(nullable = false)
    private Integer amountHalalah;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CouponWithdrawalStatus status = CouponWithdrawalStatus.PENDING;

    // حساب التحويل (IBAN) يدخله العميل بنفسه
    @Column(length = 34)
    private String iban;

    @Column(length = 500)
    private String customerNote;

    @Column(length = 500)
    private String adminNote;

    // مرجع التحويل البنكي عند الدفع
    @Column(length = 100)
    private String payoutReference;

    private Integer processedByUserId;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime processedAt;
}
