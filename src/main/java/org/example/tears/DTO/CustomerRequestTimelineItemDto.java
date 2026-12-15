package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.ReportVersionType;

import java.time.LocalDateTime;

@Data
public class CustomerRequestTimelineItemDto {
    private String itemType;
    private String title;
    private String status;
    private String description;
    private LocalDateTime date;
    private Boolean completed;
    private Boolean current;
    private Integer reportId;
    private String reportName;
    private String reportNumber;
    private Integer version;
    private ReportVersionType versionType;
    private String fileUrl;
}
