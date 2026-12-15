package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Enums.CouponStage;

import java.time.LocalDateTime;

/**
 * استخدام كوبون بعد نجاح الدفع فقط (KAN-137): مرتبط بالطلب وبمرحلة الدفع (الأولية/التقرير).
 * paymentRef فريد لكل عملية دفع: تكرار callback/webhook لا يسجّل الاستخدام مرتين.
 * الطلب صار ManyToOne: نفس الطلب قد يستخدم كوبونًا في الدفعة الأولية وآخر في دفعة التقرير.
 */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(
        name = "coupon_usages",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_coupon_usage_payment_ref",
                        columnNames = {"payment_ref"}
                )
        },
        indexes = {
                @Index(name = "idx_coupon_usage_coupon_customer", columnList = "coupon_id, customer_id"),
                @Index(name = "idx_coupon_usage_request", columnList = "request_id")
        }
)
public class CouponUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne
    @JoinColumn(name = "coupon_id", nullable = false)
    private Coupon coupon;

    @ManyToOne
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne
    @JoinColumn(name = "request_id", nullable = false)
    private CarServiceRequest request;

    private LocalDateTime usedAt;

    // SERVICE = الدفعة الأولية، REPORT = دفعة التقرير/القطع (null للسجلات القديمة)
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private CouponStage paymentStage;

    // مرجع عملية الدفع الناجحة: INTENT:{id} أو WALLET-INITIAL:{requestId} (null للسجلات القديمة)
    @Column(name = "payment_ref", length = 64)
    private String paymentRef;

    // قيمة الخصم الممنوح والمبلغ المدفوع بعده (ريال)
    private Double discountAmount;

    private Double paidAmount;
}
