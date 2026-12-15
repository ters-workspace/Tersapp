package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.InvoiceType;

import java.time.LocalDateTime;

/** بيانات الفاتورة بدون رابط عام؛ الملف يُنزَّل فقط عبر downloadPath بعد التحقق من الصلاحية. */
@Data
public class InvoiceDto {
    private Integer id;
    private Integer requestId;
    private InvoiceType type;
    private Integer purchaseTaskId;
    private Integer repairCycleId;
    private Integer repairCycleNumber;
    private Integer reportId;
    private String reportNumber;
    private Integer uploadedByEmployeeId;
    private String uploadedByName;
    private String originalName;
    private String contentType;
    private Long sizeBytes;
    private String note;
    private LocalDateTime uploadedAt;
    private String downloadPath;
}
