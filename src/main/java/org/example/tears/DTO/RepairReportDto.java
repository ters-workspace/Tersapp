package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.ReportVersionType;

import java.time.LocalDateTime;
import java.util.List;

// تقرير إصلاح (إصدار واحد) كما يراه موظف الصيانة
@Data
public class RepairReportDto {
    private Integer reportId;
    private String reportNumber;
    private Integer version;
    private ReportVersionType versionType;
    private Boolean latest;
    private boolean sent;
    private LocalDateTime createdAt;
    private LocalDateTime sentAt;
    private Integer createdById;
    // دورة التسعير المرتبطة بالتقرير (null للتقارير القديمة)
    private Integer pricingCycleId;
    private Integer pricingCycleNumber;
    private Integer pricingEmployeeId;
    private Double subtotal;
    private Double discountAmount;
    private Double vatAmount;
    private Double grandTotal;
    // حالة موافقة العميل: null = بانتظار القرار
    private Boolean approved;
    private List<PartReportDto> parts;
}
