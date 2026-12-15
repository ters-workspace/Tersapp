package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.ReportVersionType;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PartApprovalReportDto {
    private Integer requestId;
    private String orderNumber;
    private Integer reportId;
    private String reportNumber;
    private Integer version;
    private ReportVersionType versionType;
    private Integer pricingCycleNumber;
    private LocalDateTime sentAt;
    private List<PartApprovalItemDto> parts;
    private PartApprovalSummaryDto summary;
}
