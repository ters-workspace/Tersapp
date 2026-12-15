package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * مهمة شراء القطع لتقرير تسعير معتمد: يرسلها موظف الصيانة بعد موافقة العميل ودفعه،
 * وينفذها موظف التسعير ولا تكتمل إلا بعد إرفاق فاتورة شراء واحدة على الأقل.
 * مهمة واحدة لكل تقرير (uk_purchase_task_report) فلا يتكرر الإرسال للشراء.
 */
@Entity
@Table(name = "purchase_task",
        uniqueConstraints = @UniqueConstraint(name = "uk_purchase_task_report", columnNames = {"report_id"}))
@Getter
@Setter
@NoArgsConstructor
public class PurchaseTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_purchase_task_request"))
    private CarServiceRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_purchase_task_report"))
    private RequestReport report;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_cycle_id",
            foreignKey = @ForeignKey(name = "fk_purchase_task_pricing_cycle"))
    private PricingCycle pricingCycle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technician_id",
            foreignKey = @ForeignKey(name = "fk_purchase_task_technician"))
    private Employee technician;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_employee_id",
            foreignKey = @ForeignKey(name = "fk_purchase_task_pricing_employee"))
    private Employee pricingEmployee;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completed_by_employee_id",
            foreignKey = @ForeignKey(name = "fk_purchase_task_completed_by"))
    private Employee completedBy;

    @Column(name = "note", length = 500)
    private String note;

    public boolean isCompleted() {
        return completedAt != null;
    }
}
