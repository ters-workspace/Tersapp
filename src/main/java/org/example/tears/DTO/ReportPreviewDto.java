package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.CustomerReportStatus;
import org.example.tears.Enums.ReportVersionType;

import java.util.List;
import java.time.LocalDateTime;
@Data
public class ReportPreviewDto {

    private Integer requestId;

    private Integer reportId;

    private String reportName;

    private String reportNumber;

    private Integer version;

    private ReportVersionType versionType;

    private LocalDateTime reportDate;

    private String fileUrl;

    private String orderNumber;

    private String customerName;

    private String carModel;

    private String problemDescription;

    private Boolean customerApproved;

    private CustomerReportStatus reportStatus;

    private List<CustomerReportPartDto> parts;

    private Integer totalPartsPrice;

    private Integer totalLabor;

    private Double discount;
    private Double vatAmount;

    private String serviceType;

    private Double grandTotal;

    private Double subtotal;
    private Double afterDiscount;

    // ملخص قرارات القطع والمبلغ المستحق للقطع المعتمدة غير المدفوعة
    private PartApprovalSummaryDto approvalSummary;

}
