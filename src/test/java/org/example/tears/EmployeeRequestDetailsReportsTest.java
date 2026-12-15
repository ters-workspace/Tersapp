package org.example.tears;

import org.example.tears.Enums.ReportVersionType;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeRequestDetailsReportsTest {

    @Mock RequestReportRepository reportRepo;
    @Mock RequestApprovalRepository approvalRepo;
    @Mock WarrantyRepository warrantyRepo;
    @Mock RequestNoteRepository noteRepo;
    @Mock RequestStatusHistoryRepository statusHistoryRepo;
    @Mock RequestImageRepository imageRepo;
    @Mock PaymentIntentRepository paymentIntentRepo;

    @InjectMocks RequestMapper requestMapper;

    @Test
    void employeeDetailsContainsEveryReportWithIndependentIdsAndVersions() {
        CarServiceRequest request = new CarServiceRequest();
        request.setId(55);
        request.setOrderNumber("ORD-55");
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        request.setCreatedAt(LocalDateTime.of(2026, 3, 1, 9, 0));

        RequestReport oldReport = report(61, 1, false, ReportVersionType.PRICING, request);
        RequestReport currentReport = report(62, 2, true,
                ReportVersionType.CUSTOMER_MODIFICATION, request);
        when(reportRepo.findByRequest_IdAndLatestTrue(55)).thenReturn(Optional.of(currentReport));
        when(reportRepo.findByRequest_IdOrderByCreatedAtAsc(55))
                .thenReturn(List.of(oldReport, currentReport));
        when(approvalRepo.findByReport_Id(61)).thenReturn(Optional.of(approval(oldReport, false)));
        when(approvalRepo.findByReport_Id(62)).thenReturn(Optional.of(approval(currentReport, null)));
        when(statusHistoryRepo.findByRequest_IdOrderByChangedAtAsc(55)).thenReturn(List.of());
        when(imageRepo.findByRequest_Id(55)).thenReturn(List.of());
        when(noteRepo.findByRequestOrderByCreatedAtAsc(request)).thenReturn(List.of());
        when(paymentIntentRepo.findAllForRequest(55)).thenReturn(List.of());

        var details = requestMapper.toEmployeeDetailsDto(request);

        assertEquals(2, details.getReports().size());
        assertEquals(61, details.getReports().get(0).getReportId());
        assertEquals("تقرير التسعير - الإصدار 1", details.getReports().get(0).getReportName());
        assertEquals("REJECTED", details.getReports().get(0).getStatus());
        assertEquals(62, details.getReports().get(1).getReportId());
        assertEquals("التقرير المعدل - الإصدار 2", details.getReports().get(1).getReportName());
        assertEquals("PENDING", details.getReports().get(1).getStatus());
        assertTrue(details.getReports().get(1).getPreviewUrl().contains("/reports/62/preview"));
    }

    private RequestReport report(Integer id, Integer version, boolean latest,
                                 ReportVersionType type, CarServiceRequest request) {
        RequestReport report = new RequestReport();
        report.setId(id);
        report.setVersion(version);
        report.setLatest(latest);
        report.setVersionType(type);
        report.setReportNumber("PR-" + id);
        report.setRequest(request);
        report.setCreatedAt(LocalDateTime.of(2026, 3, id - 60, 9, 0));
        return report;
    }

    private RequestApproval approval(RequestReport report, Boolean approved) {
        RequestApproval approval = new RequestApproval();
        approval.setReport(report);
        approval.setApproved(approved);
        return approval;
    }
}
