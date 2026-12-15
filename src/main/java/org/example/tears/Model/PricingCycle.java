package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.example.tears.Enums.PricingCycleStatus;

import java.time.LocalDateTime;

/**
 * دورة تسعير واحدة: كل مرة يرسل فيها موظف الصيانة القطع لموظف التسعير.
 * كل تقرير إصلاح يُنشأ بعد دورة تسعير يرتبط بها (request_report.pricing_cycle_id).
 * السجلات لا تُحذف ولا تُستبدل.
 */
@Entity
@Table(name = "pricing_cycle",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_pricing_cycle_request_number",
                columnNames = {"request_id", "cycle_number"}))
@Getter
@Setter
@NoArgsConstructor
public class PricingCycle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    private CarServiceRequest request;

    @Column(name = "cycle_number", nullable = false)
    private Integer cycleNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technician_id")
    private Employee technician;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_employee_id")
    private Employee pricingEmployee;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(32)", nullable = false)
    private PricingCycleStatus status;

    private LocalDateTime sentAt;

    private LocalDateTime startedAt;

    private LocalDateTime pricedAt;

    /** دورة الفحص التي بدأت فيها دورة التسعير (NULL للدورات السابقة لهذه الميزة). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspection_cycle_id",
            foreignKey = @ForeignKey(name = "fk_pricing_cycle_inspection_cycle"))
    private InspectionCycle inspectionCycle;
}
