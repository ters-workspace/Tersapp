package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.EmployeeReportCardDto;
import org.example.tears.DTO.ReportPreviewDto;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.OutDTO.EmployeeRequestDetailsDto;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminRequestReportService {

    private final CarServiceRequestRepository requestRepo;
    private final RequestMapper requestMapper;
    private final RequestApprovalService requestApprovalService;

    @Transactional(readOnly = true)
    public EmployeeRequestDetailsDto getRequestDetails(Integer requestId) {
        var request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        EmployeeRequestDetailsDto details = requestMapper.toEmployeeDetailsDto(request);
        for (EmployeeReportCardDto report : details.getReports()) {
            report.setPreviewUrl(reportUrl(requestId, report.getReportId(), "preview"));
            report.setFileUrl(reportUrl(requestId, report.getReportId(), "download"));
        }
        return details;
    }

    public List<EmployeeReportCardDto> getReports(Integer requestId) {
        return requestApprovalService.getAdminRequestReports(requestId);
    }

    public ReportPreviewDto previewReport(Integer requestId, Integer reportId) {
        return requestApprovalService.getAdminReportPreview(requestId, reportId);
    }

    public ResponseEntity<byte[]> downloadReport(Integer requestId, Integer reportId)
            throws Exception {
        return requestApprovalService.downloadAdminReport(requestId, reportId);
    }

    private String reportUrl(Integer requestId, Integer reportId, String action) {
        return "/api/v1/tears/admin/requests/" + requestId
                + "/reports/" + reportId + "/" + action;
    }
}
