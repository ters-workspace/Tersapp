package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Data;
import org.example.tears.Enums.ReportVersionType;

import java.time.LocalDateTime;
@Entity
@Data
public class RequestReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer version;

    private Boolean latest;

    private boolean sent;

    private LocalDateTime createdAt;

    private String reportNumber;

    // منشئ التقرير: موظف الصيانة (التقارير القديمة قد تحمل موظف التسعير)
    @ManyToOne
    private Employee createdBy;

    @ManyToOne
    private CarServiceRequest request;

    @Enumerated(EnumType.STRING)
    private ReportVersionType versionType;

    // دورة التسعير التي بُني عليها التقرير (NULL للتقارير القديمة)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_cycle_id")
    private PricingCycle pricingCycle;

    // مبالغ التقرير وقت إنشائه، حتى لا يضيع التاريخ عند إعادة التسعير
    private Double subtotal;

    private Double discountAmount;

    private Double vatAmount;

    private Double grandTotal;

    private LocalDateTime sentAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sent_by_id")
    private Employee sentBy;
}
