package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
public class RequestApproval {

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Integer id;

        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "request_id", nullable = false)
        private CarServiceRequest request;

        // قرار مستقل لكل نسخة تقرير، مع إبقاء الموافقات القديمة كسجل تاريخي.
        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "report_id", nullable = false, unique = true)
        private RequestReport report;

        // null = ينتظر, true = موافق, false = مرفوض
        private Boolean approved;

        private LocalDateTime decisionAt;

        @Column(length = 500)
        private String customerNote;

        // آخر طلب تعديل من العميل على هذا الإصدار (الإصدار التالي يصبح CUSTOMER_MODIFICATION)
        private LocalDateTime modificationRequestedAt;
    }
