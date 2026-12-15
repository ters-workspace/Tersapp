package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.example.tears.Enums.PartDecision;

import java.time.LocalDateTime;

/**
 * قرار العميل على قطعة واحدة في إصدار تقرير واحد.
 * - part: صف القطعة المجمّد داخل التقرير (report_id = التقرير).
 * - sourcePartId: قطعة العمل الأصلية (هوية القطعة عبر الإصدارات والدورات).
 * قرار واحد فقط لكل (تقرير، قطعة)؛ التغييرات قبل الدفع تُحفظ في request_part_change.
 */
@Getter
@Setter
@Entity
@Table(name = "request_part_decision",
        uniqueConstraints = @UniqueConstraint(name = "uk_part_decision_report_part",
                columnNames = {"report_id", "part_id"}),
        indexes = @Index(name = "idx_part_decision_request", columnList = "request_id"))
public class RequestPartDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private CarServiceRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id", nullable = false)
    private RequestReport report;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "part_id", nullable = false)
    private RequestPart part;

    @Column(name = "source_part_id")
    private Integer sourcePartId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_cycle_id")
    private PricingCycle pricingCycle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(16)", nullable = false)
    private PartDecision decision;

    @Column(length = 500)
    private String note;

    @Column(name = "decided_at", nullable = false)
    private LocalDateTime decidedAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
