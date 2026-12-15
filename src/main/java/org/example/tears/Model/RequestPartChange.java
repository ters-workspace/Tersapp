package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.example.tears.Enums.PartChangeAction;
import org.example.tears.Enums.StaffRequestStatus;

import java.time.LocalDateTime;

/**
 * سجل تاريخي لكل تعديل على قطع الطلب (إضافة/تعديل/حذف/تسعير).
 * part_id رقم القطعة وقت التعديل (بدون مفتاح أجنبي حتى يبقى السجل بعد حذف قطعة العمل).
 */
@Entity
@Table(name = "request_part_change",
        indexes = @Index(name = "idx_part_change_request_time", columnList = "request_id, changed_at"))
@Getter
@Setter
@NoArgsConstructor
public class RequestPartChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    private CarServiceRequest request;

    @Column(name = "part_id")
    private Integer partId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_cycle_id")
    private PricingCycle pricingCycle;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(16)", nullable = false)
    private PartChangeAction action;

    @Column(name = "changed_by")
    private Integer changedBy;

    @Column(name = "changed_by_role", length = 32)
    private String changedByRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_status", columnDefinition = "varchar(32)")
    private StaffRequestStatus requestStatus;

    @Column(name = "old_value", columnDefinition = "TEXT")
    private String oldValue;

    @Column(name = "new_value", columnDefinition = "TEXT")
    private String newValue;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;
}
