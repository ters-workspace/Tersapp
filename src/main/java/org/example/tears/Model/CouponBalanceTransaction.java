package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.example.tears.Enums.CouponBalanceTxType;
import org.example.tears.Enums.CouponType;

import java.time.LocalDateTime;

/**
 * سجل حركات رصيد الكوبون (KAN-138): إيداع (عمولة) وسحب وتحويل للمحفظة.
 * الرصيد = مجموع الحركات لكل عميل ونوع رصيد. reference فريد لمنع تكرار نفس الحركة.
 */
@Entity
@Data
@NoArgsConstructor
@Table(
        name = "coupon_balance_transactions",
        uniqueConstraints = @UniqueConstraint(name = "uk_coupon_balance_tx_reference", columnNames = {"reference"}),
        indexes = @Index(name = "idx_coupon_balance_tx_owner", columnList = "customer_id, balance_kind")
)
public class CouponBalanceTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    // صاحب الرصيد
    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Customer customer;

    // الكوبون مصدر العمولة (null لحركات السحب/التحويل)
    @ManyToOne
    @JoinColumn(name = "coupon_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Coupon coupon;

    // الاستخدام الذي ولّد العمولة
    @ManyToOne
    @JoinColumn(name = "coupon_usage_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private CouponUsage usage;

    @ManyToOne
    @JoinColumn(name = "withdrawal_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private CouponWithdrawalRequest withdrawal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CouponBalanceTxType type;

    // MARKETING (قابل للسحب) أو FRIENDS_FAMILY (داخل التطبيق فقط)
    @Enumerated(EnumType.STRING)
    @Column(name = "balance_kind", nullable = false, length = 32)
    private CouponType balanceKind;

    // دائمًا موجب بالهللة؛ الإشارة من type
    @Column(nullable = false)
    private Integer amountHalalah;

    @Column(nullable = false, length = 80)
    private String reference;

    private String note;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public int signedAmount() {
        int amount = amountHalalah == null ? 0 : amountHalalah;
        return type != null && type.isCredit() ? amount : -amount;
    }
}
