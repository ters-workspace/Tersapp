package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.example.tears.Enums.InspectionCycleTrigger;

import java.time.LocalDateTime;

/**
 * دورة فحص للطلب: الأولى بعد الاستلام، وكل رجوع من «قيد الاختبار» إلى «جاري الفحص» يبدأ دورة جديدة.
 * دورات التسعير (ومنها التقارير والمدفوعات والشراء والإصلاح) ترتبط بدورة الفحص التي بدأت فيها.
 * السجلات لا تُحذف ولا تُستبدل.
 */
@Entity
@Table(name = "inspection_cycle",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_inspection_cycle_request_number",
                columnNames = {"request_id", "cycle_number"}))
@Getter
@Setter
@NoArgsConstructor
public class InspectionCycle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_inspection_cycle_request"))
    private CarServiceRequest request;

    @Column(name = "cycle_number", nullable = false)
    private Integer cycleNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_reason", columnDefinition = "varchar(32)", nullable = false)
    private InspectionCycleTrigger trigger;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "started_by_employee_id",
            foreignKey = @ForeignKey(name = "fk_inspection_cycle_employee"))
    private Employee startedBy;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;
}
