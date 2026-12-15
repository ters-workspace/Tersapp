package org.example.tears.DTO;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PurchaseTaskDto {
    private Integer taskId;
    private Integer requestId;
    private String orderNumber;
    private Integer reportId;
    private String reportNumber;
    private Integer reportVersion;
    private Integer pricingCycleNumber;
    private Integer technicianId;
    private String technicianName;
    private Integer pricingEmployeeId;
    private String pricingEmployeeName;
    private LocalDateTime sentAt;
    private LocalDateTime completedAt;
    private boolean completed;
    private String note;
    private List<PurchasePartDto> parts;
    /** عدد فواتير الشراء المرفقة (للجميع)؛ تفاصيلها في invoices لمن يحق له الاطلاع فقط. */
    private int invoiceCount;
    private List<InvoiceDto> invoices;
}
