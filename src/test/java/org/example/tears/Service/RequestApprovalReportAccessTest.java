package org.example.tears.Service;

import org.example.tears.Api.ApiException;
import org.example.tears.Enums.ReportVersionType;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Customer;
import org.example.tears.Model.RequestReport;
import org.example.tears.Repository.*;
import org.example.tears.Mapper.RequestMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RequestApprovalReportAccessTest {

    @Mock RequestApprovalRepository approvalRepo;
    @Mock RequestPartRepository partRepo;
    @Mock CarServiceRequestRepository requestRepo;
    @Mock RequestReportRepository reportRepo;
    @Mock NotificationService notificationService;
    @Mock RequestPricingService requestPricingService;
    @Mock LocationRepository locationRepository;
    @Mock SocketService socketService;
    @Mock RequestMapper requestMapper;
    @Mock WarrantyRepository warrantyRepo;
    @Mock CarServiceRequestService carServiceRequestService;
    @Mock WarrantyService warrantyService;
    @Mock AppointmentService appointmentService;
    @Mock RequestNoteRepository noteRepo;
    @Mock RequestQueryService requestQueryService;
    @Mock RequestStatusHistoryRepository statusHistoryRepo;
    @Mock PaymentIntentRepository paymentIntentRepo;
    @Mock org.example.tears.Service.PartApprovalService partApprovalService;

    @InjectMocks RequestApprovalService service;

    @Test
    void customerCanPreviewAndDownloadOwnReport() throws Exception {
        Customer customer = customer(1);
        CarServiceRequest request = request(4, customer);
        RequestReport report = report(40, request);
        when(reportRepo.findById(40)).thenReturn(Optional.of(report));
        when(partRepo.findByReport_Id(40)).thenReturn(List.of());
        when(approvalRepo.findByReport_Id(40)).thenReturn(Optional.empty());
        ResponseEntity<byte[]> pdf = ResponseEntity.ok(new byte[0]);
        when(requestPricingService.generatePdf(report)).thenReturn(pdf);

        assertEquals(40, service.getReportByReportId(40, customer).getReportId());
        assertSame(pdf, service.downloadCustomerReportByReportId(40, customer));
    }

    @Test
    void customerCannotPreviewOrDownloadAnotherCustomersReport() throws Exception {
        Customer owner = customer(1);
        Customer other = customer(2);
        RequestReport report = report(40, request(4, owner));
        when(reportRepo.findById(40)).thenReturn(Optional.of(report));

        assertThrows(ApiException.class, () -> service.getReportByReportId(40, other));
        assertThrows(ApiException.class, () -> service.downloadCustomerReportByReportId(40, other));
        verifyNoInteractions(requestPricingService);
    }

    @Test
    void adminReportListContainsEveryVersionAndUsesAdminUrls() {
        when(requestRepo.findById(4)).thenReturn(Optional.of(request(4, customer(1))));
        RequestReport oldReport = report(40, request(4, customer(1)));
        oldReport.setVersion(1);
        oldReport.setLatest(false);
        RequestReport currentReport = report(41, request(4, customer(1)));
        currentReport.setVersion(2);
        currentReport.setLatest(true);
        when(reportRepo.findByRequest_IdOrderByCreatedAtAsc(4))
                .thenReturn(List.of(oldReport, currentReport));
        when(approvalRepo.findByReport_Id(40)).thenReturn(Optional.empty());
        when(approvalRepo.findByReport_Id(41)).thenReturn(Optional.empty());

        var reports = service.getAdminRequestReports(4);

        assertEquals(2, reports.size());
        assertEquals(40, reports.get(0).getReportId());
        assertTrue(reports.get(0).getPreviewUrl().contains("/admin/requests/4/reports/40/preview"));
        assertTrue(reports.get(1).getFileUrl().contains("/admin/requests/4/reports/41/download"));
    }

    @Test
    void adminCanPreviewAndDownloadExactReportButCannotCrossRequestIds() throws Exception {
        CarServiceRequest request = request(4, customer(1));
        RequestReport report = report(40, request);
        when(requestRepo.findById(4)).thenReturn(Optional.of(request));
        when(reportRepo.findById(40)).thenReturn(Optional.of(report));
        when(partRepo.findByReport_Id(40)).thenReturn(List.of());
        when(approvalRepo.findByReport_Id(40)).thenReturn(Optional.empty());
        ResponseEntity<byte[]> pdf = ResponseEntity.ok(new byte[0]);
        when(requestPricingService.generatePdf(report)).thenReturn(pdf);

        assertEquals(40, service.getAdminReportPreview(4, 40).getReportId());
        assertSame(pdf, service.downloadAdminReport(4, 40));

        when(reportRepo.findById(40)).thenReturn(Optional.of(report(40, request(9, customer(1)))));
        ApiException exception = assertThrows(ApiException.class,
                () -> service.getAdminReportPreview(4, 40));
        assertEquals(404, exception.getStatus());
    }

    private static Customer customer(int id) {
        Customer customer = new Customer();
        customer.setId(id);
        return customer;
    }

    private static CarServiceRequest request(int id, Customer customer) {
        CarServiceRequest request = new CarServiceRequest();
        request.setId(id);
        request.setCustomer(customer);
        return request;
    }

    private static RequestReport report(int id, CarServiceRequest request) {
        RequestReport report = new RequestReport();
        report.setId(id);
        report.setVersion(1);
        report.setVersionType(ReportVersionType.PRICING);
        report.setRequest(request);
        return report;
    }
}
