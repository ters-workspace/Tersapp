package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.example.tears.Enums.LegacyPaymentSource;
import org.example.tears.Enums.PaymentItemStatus;

import java.time.LocalDateTime;

/**
 * القطع التي تغطيها محاولة دفع واحدة.
 * settledPartId يُملأ فقط عند تأكيد السداد ويحمل هوية قطعة العمل (أو صف التقرير للتقارير القديمة)،
 * وعليه قيد UNIQUE: لا يمكن أن تُعتمد القطعة نفسها مدفوعة مرتين على مستوى قاعدة البيانات.
 */
@Getter
@Setter
@Entity
@Table(name = "payment_intent_part",
        uniqueConstraints = @UniqueConstraint(name = "uk_payment_part_settled",
                columnNames = {"settled_part_id"}),
        indexes = {
                @Index(name = "idx_payment_part_intent", columnList = "payment_intent_id"),
                @Index(name = "idx_payment_part_source", columnList = "source_part_id")
        })
public class PaymentIntentPart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    // NULL فقط لسجل مُرحَّل دليله حركة محفظة قديمة (legacySource = LEGACY_WALLET)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_intent_id")
    private PaymentIntent paymentIntent;

    // يُملأ فقط لسجلات الترحيل من الدفع الكامل القديم
    @Enumerated(EnumType.STRING)
    @Column(name = "legacy_source", columnDefinition = "varchar(32)")
    private LegacyPaymentSource legacySource;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wallet_transaction_id",
            foreignKey = @ForeignKey(name = "fk_payment_part_wallet_tx"))
    private WalletTransaction walletTransaction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private CarServiceRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id", nullable = false)
    private RequestReport report;

    // صف القطعة داخل التقرير الذي دُفع عنه (أو قطعة العمل في الترحيل من الدفع الكامل القديم)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "part_id", nullable = false)
    private RequestPart part;

    @Column(name = "source_part_id", nullable = false)
    private Integer sourcePartId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_cycle_id")
    private PricingCycle pricingCycle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decision_id")
    private RequestPartDecision decision;

    // (سعر الوحدة × الكمية + الأجور) من نسخة التقرير، قبل الخصم والضريبة
    @Column(name = "line_amount", nullable = false)
    private Double lineAmount;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(16)", nullable = false)
    private PaymentItemStatus status;

    @Column(name = "settled_part_id")
    private Integer settledPartId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "settled_at")
    private LocalDateTime settledAt;
}
