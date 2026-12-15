package org.example.tears;

import org.example.tears.DTO.CustomerRequestTimelineItemDto;
import org.example.tears.DTO.PartPaymentHistoryDto;
import org.example.tears.Enums.PaymentIntentType;
import org.example.tears.Enums.PaymentStatus;
import org.example.tears.Enums.ReportVersionType;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerRequestTimelineTest {

    @Mock RequestApprovalRepository approvalRepo;
    @Mock RequestPartRepository partRepo;
    @Mock CarServiceRequestRepository requestRepo;
    @Mock RequestReportRepository reportRepo;
    @Mock NotificationService notificationService;
    @Mock RequestPricingService requestPricingService;
    @Mock LocationRepository locationRepository;
    @Mock SocketService socketService;
    @Mock org.example.tears.Mapper.RequestMapper requestMapper;
    @Mock WarrantyRepository warrantyRepo;
    @Mock CarServiceRequestService carServiceRequestService;
    @Mock WarrantyService warrantyService;
    @Mock AppointmentService appointmentService;
    @Mock RequestNoteRepository noteRepo;
    @Mock RequestQueryService requestQueryService;
    @Mock RequestStatusHistoryRepository statusHistoryRepo;
    @Mock PaymentIntentRepository paymentIntentRepo;
    @Mock PartApprovalService partApprovalService;

    @InjectMocks RequestApprovalService service;

    @Test
    void timelineIncludesOldAndLatestReportsStatusActionsAndPayments() {
        Customer customer = customer(4);
        CarServiceRequest request = request(12, customer);

        RequestReport first = report(31, 1, false, ReportVersionType.PRICING, request,
                LocalDateTime.of(2026, 1, 1, 10, 0));
        RequestReport second = report(32, 2, true, ReportVersionType.CUSTOMER_MODIFICATION, request,
                LocalDateTime.of(2026, 1, 2, 10, 0));

        RequestApproval firstApproval = new RequestApproval();
        firstApproval.setReport(first);
        firstApproval.setApproved(false);

        RequestApproval secondApproval = new RequestApproval();
        secondApproval.setReport(second);

        RequestStatusHistory history = new RequestStatusHistory();
        history.setRequest(request);
        history.setStaffStatus(StaffRequestStatus.PARTS_REGISTERING);
        history.setChangedAt(LocalDateTime.of(2026, 1, 1, 9, 0));

        PaymentIntent payment = new PaymentIntent();
        payment.setType(PaymentIntentType.FINAL_PAYMENT);
        payment.setReport(second);
        payment.setPaymentStatus(PaymentStatus.PAID);
        payment.setPaidAt(LocalDateTime.of(2026, 1, 3, 10, 0));

        when(requestRepo.findById(12)).thenReturn(Optional.of(request));
        when(reportRepo.findByRequest_IdOrderByCreatedAtAsc(12)).thenReturn(List.of(first, second));
        when(approvalRepo.findByReport_IdIn(anyList())).thenReturn(List.of(firstApproval, secondApproval));
        when(statusHistoryRepo.findByRequest_IdOrderByChangedAtAsc(12)).thenReturn(List.of(history));
        when(paymentIntentRepo.findAllForRequest(12)).thenReturn(List.of(payment));

        List<CustomerRequestTimelineItemDto> timeline =
                service.getCustomerRequestTimeline(12, customer);

        assertEquals(4, timeline.size());
        assertEquals("ACTION", timeline.get(0).getItemType());
        assertEquals("تسجيل القطع المطلوبة", timeline.get(0).getTitle());
        assertEquals(31, timeline.get(1).getReportId());
        assertEquals("تقرير التسعير - الإصدار 1", timeline.get(1).getReportName());
        assertEquals(32, timeline.get(2).getReportId());
        assertEquals("التقرير المعدل - الإصدار 2", timeline.get(2).getReportName());
        assertEquals("PAYMENT", timeline.get(3).getItemType());
        assertTrue(timeline.get(3).getCompleted());
    }

    @Test
    void legacyWalletSettlementShowsAsPaidDespiteAbandonedFinalIntent() {
        // مثل الطلب 75: محاولة FINAL_PAYMENT قديمة بقيت INITIATED، والسداد الفعلي حركة محفظة مُرحَّلة
        Customer customer = customer(4);
        CarServiceRequest request = request(12, customer);
        request.setFinalPaid(true);
        RequestReport paidReport = report(49, 1, true, ReportVersionType.PRICING, request,
                LocalDateTime.of(2026, 8, 19, 12, 58));

        PaymentIntent abandoned = new PaymentIntent();
        abandoned.setType(PaymentIntentType.FINAL_PAYMENT);
        abandoned.setPaymentStatus(PaymentStatus.INITIATED);
        abandoned.setCreatedAt(LocalDateTime.of(2026, 11, 9, 14, 0));
        abandoned.setExpiresAt(LocalDateTime.of(2026, 11, 9, 14, 30));

        PartPaymentHistoryDto wallet = new PartPaymentHistoryDto();
        wallet.setStatus(PaymentStatus.PAID);
        wallet.setReportId(49);
        wallet.setPaidAt(LocalDateTime.of(2026, 11, 6, 15, 28));

        when(requestRepo.findById(12)).thenReturn(Optional.of(request));
        when(reportRepo.findByRequest_IdOrderByCreatedAtAsc(12)).thenReturn(List.of(paidReport));
        when(approvalRepo.findByReport_IdIn(anyList())).thenReturn(List.of());
        when(statusHistoryRepo.findByRequest_IdOrderByChangedAtAsc(12)).thenReturn(List.of());
        when(paymentIntentRepo.findAllForRequest(12)).thenReturn(List.of(abandoned));
        when(partApprovalService.paymentHistory(12)).thenReturn(List.of(wallet));
        when(reportRepo.findById(49)).thenReturn(Optional.of(paidReport));

        List<CustomerRequestTimelineItemDto> payments = service.getCustomerRequestTimeline(12, customer)
                .stream().filter(i -> "PAYMENT".equals(i.getItemType())).toList();

        assertEquals(2, payments.size());
        CustomerRequestTimelineItemDto paid = payments.stream()
                .filter(i -> PaymentStatus.PAID.name().equals(i.getStatus())).findFirst().orElseThrow();
        assertTrue(paid.getCompleted());
        assertEquals(49, paid.getReportId());
        assertEquals(LocalDateTime.of(2026, 11, 6, 15, 28), paid.getDate());
        CustomerRequestTimelineItemDto stale = payments.stream()
                .filter(i -> PaymentStatus.INITIATED.name().equals(i.getStatus())).findFirst().orElseThrow();
        assertFalse(stale.getCurrent());
        assertFalse(stale.getCompleted());
    }

    @Test
    void previewLoadsTheSelectedHistoricalReport() {
        Customer customer = customer(5);
        CarServiceRequest request = request(15, customer);
        RequestReport historical = report(41, 1, false, ReportVersionType.PRICING, request,
                LocalDateTime.of(2026, 2, 1, 10, 0));

        when(reportRepo.findById(41)).thenReturn(Optional.of(historical));
        when(partRepo.findByReport_Id(41)).thenReturn(List.of());
        when(approvalRepo.findByReport_Id(41)).thenReturn(Optional.empty());

        var preview = service.getReportByReportId(41, customer);

        assertEquals(41, preview.getReportId());
        assertEquals("PR-000041", preview.getReportNumber());
        assertEquals(1, preview.getVersion());
        assertEquals(ReportVersionType.PRICING, preview.getVersionType());
    }

    private Customer customer(Integer id) {
        Customer customer = new Customer();
        customer.setId(id);
        return customer;
    }

    private CarServiceRequest request(Integer id, Customer customer) {
        CarServiceRequest request = new CarServiceRequest();
        request.setId(id);
        request.setCustomer(customer);
        request.setOrderNumber("ORD-" + id);
        request.setDiscount(0.0);
        return request;
    }

    private RequestReport report(Integer id, Integer version, boolean latest,
                                 ReportVersionType type, CarServiceRequest request,
                                 LocalDateTime createdAt) {
        RequestReport report = new RequestReport();
        report.setId(id);
        report.setVersion(version);
        report.setLatest(latest);
        report.setVersionType(type);
        report.setReportNumber(String.format("PR-%06d", id));
        report.setRequest(request);
        report.setCreatedAt(createdAt);
        return report;
    }
}
