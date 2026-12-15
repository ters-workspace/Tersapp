package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.ReportVersionType;

import java.time.LocalDateTime;

@Data
public class EmployeeReportCardDto {
    private Integer reportId;
    private String reportName;
    private String reportNumber;
    private Integer version;
    private ReportVersionType versionType;
    private String status;
    private LocalDateTime createdAt;
    private Boolean latest;
    private Boolean sent;
    private String previewUrl;
    private String fileUrl;
}
