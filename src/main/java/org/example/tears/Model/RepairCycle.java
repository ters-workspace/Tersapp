package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.example.tears.Enums.RepairCycleEndReason;

import java.time.LocalDateTime;

/**
 * دورة إصلاح: تبدأ عند كل دخول إلى «جاري الإصلاح» وتنتهي بالانتقال إلى «قيد الاختبار»
 * (بشرط فاتورة إصلاح لهذه الدورة) أو بإضافة قطع جديدة. السجلات لا تُحذف.
 */
@Entity
@Table(name = "repair_cycle",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_repair_cycle_request_number",
                columnNames = {"request_id", "cycle_number"}))
@Getter
@Setter
@NoArgsConstructor
public class RepairCycle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_repair_cycle_request"))
    private CarServiceRequest request;

    @Column(name = "cycle_number", nullable = false)
    private Integer cycleNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id",
            foreignKey = @ForeignKey(name = "fk_repair_cycle_report"))
    private RequestReport report;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_task_id",
            foreignKey = @ForeignKey(name = "fk_repair_cycle_purchase_task"))
    private PurchaseTask purchaseTask;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technician_id",
            foreignKey = @ForeignKey(name = "fk_repair_cycle_technician"))
    private Employee technician;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", columnDefinition = "varchar(32)")
    private RepairCycleEndReason endReason;

    public boolean isOpen() {
        return endedAt == null;
    }
}
