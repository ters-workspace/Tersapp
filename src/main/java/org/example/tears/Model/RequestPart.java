package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
@Data
@Getter
@Setter
@Entity
public class RequestPart {

                @Id
                @GeneratedValue(strategy = GenerationType.IDENTITY)
                private Integer id;

                private String name;

                private String type;

                private Integer quantity;

                 private String notes;

                // يعدلها موظف التسعير
                private Integer finalPrice;

                // محسوبة تلقائي
                private Integer laborCost;

                private Boolean priced = false;

                @ManyToOne
                @JoinColumn(name = "request_id")
                private CarServiceRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id")
    private RequestReport report;

    // لنسخ التقرير فقط: معرّف قطعة العمل التي نُسخت منها (هوية القطعة عبر الإصدارات).
    // NULL لقطع العمل نفسها وللنسخ القديمة قبل هذا التعديل.
    @Column(name = "source_part_id")
    private Integer sourcePartId;
        }
