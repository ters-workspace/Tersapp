package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.CustomerReportStatus;
import org.example.tears.Enums.RequestState;
import org.example.tears.Enums.ReportVersionType;

import java.time.LocalDateTime;
@Data
public class CustomerReportCardDto {

    private Integer requestId;

    private Integer reportId;

    private String reportNumber;

    private String reportName;

    private Integer version;

    private ReportVersionType versionType;

    private String fileUrl;

    private String orderNumber;

    private String serviceType;

    private CustomerReportStatus reportStatus;

    private RequestState requestState;

    private LocalDateTime reportDate;
}
