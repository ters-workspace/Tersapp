package org.example.tears.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.example.tears.Enums.InvoiceType;

import java.time.LocalDateTime;

/**
 * فاتورة داخلية (شراء أو إصلاح). الملف محفوظ خارج مجلد uploads العام ولا يُقدَّم إلا عبر
 * InvoiceService بعد التحقق من InvoiceAccessPolicy. السجلات لا تُحذف.
 * - PURCHASE: مرتبطة بمهمة الشراء (أي بالتقرير المعتمد كاملًا).
 * - REPAIR: مرتبطة بدورة الإصلاح.
 * تكرار نفس الملف داخل المهمة/الدورة نفسها ممنوع (uk_invoice_*_hash).
 */
@Entity
@Table(name = "request_invoice",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_invoice_purchase_hash",
                        columnNames = {"purchase_task_id", "content_sha256"}),
                @UniqueConstraint(name = "uk_invoice_repair_hash",
                        columnNames = {"repair_cycle_id", "content_sha256"})
        })
@Getter
@Setter
@NoArgsConstructor
public class RequestInvoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_invoice_request"))
    private CarServiceRequest request;

    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_type", columnDefinition = "varchar(16)", nullable = false)
    private InvoiceType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_task_id",
            foreignKey = @ForeignKey(name = "fk_invoice_purchase_task"))
    private PurchaseTask purchaseTask;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "repair_cycle_id",
            foreignKey = @ForeignKey(name = "fk_invoice_repair_cycle"))
    private RepairCycle repairCycle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id",
            foreignKey = @ForeignKey(name = "fk_invoice_report"))
    private RequestReport report;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by_employee_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_invoice_uploaded_by"))
    private Employee uploadedBy;

    @Column(name = "storage_key", nullable = false, length = 255)
    private String storageKey;

    @Column(name = "original_name", length = 255)
    private String originalName;

    @Column(name = "content_type", length = 100)
    private String contentType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;
}
