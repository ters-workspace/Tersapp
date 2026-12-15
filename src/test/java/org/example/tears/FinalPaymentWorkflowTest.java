package org.example.tears;

import jakarta.servlet.http.HttpServletRequest;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.RejectReportDto;
import org.example.tears.DTO.DeliveryRequestDto;
import org.example.tears.Enums.CustomerRequestStatus;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Model.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * المسارات القائمة للدفعة النهائية والرفض بعد التحويل إلى الموافقة/الدفع لكل قطعة.
 * تفاصيل الحسابات والحالات في PartApprovalPaymentTest (خدمات حقيقية).
 */
@ExtendWith(MockitoExtension.class)
class FinalPaymentWorkflowTest {

    @Mock PaymentIntentRepository paymentIntentRepository;
    @Mock CarServiceRequestRepository requestRepository;
    @Mock CarServiceRequestService carServiceRequestService;
    @Mock NotificationService notificationService;
    @Mock RequestApprovalRepository approvalRepo;
    @Mock RequestReportRepository reportRepo;
    @Mock AuthService authService;
    @Mock WalletService walletService;
    @Mock SocketService socketService;
    @Mock AppointmentService appointmentService;
    @Mock CouponService couponService;
    @Mock PartPaymentService partPaymentService;
    @Mock HttpServletRequest httpRequest;

    @InjectMocks PaymentIntentService paymentIntentService;

    @Mock RequestPartRepository partRepository;
    @Mock RequestPricingService requestPricingService;
    @Mock LocationRepository locationRepository;
    @Mock RequestMapper requestMapper;
    @Mock WarrantyRepository warrantyRepository;
    @Mock WarrantyService warrantyService;
    @Mock RequestNoteRepository noteRepository;
    @Mock RequestQueryService requestQueryService;
    @Mock PartApprovalService partApprovalService;

    @InjectMocks RequestApprovalService requestApprovalService;

    @Test
    void finalWalletPaymentChargesNothingWhenNoPartIsApproved() {
        Customer customer = customer(7);
        when(authService.getAuthenticatedUser(httpRequest)).thenReturn(customer.getUser());

        CarServiceRequest request = new CarServiceRequest();
        request.setId(19);
        request.setCustomer(customer);
        request.setOrderNumber("ORD-19");
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        request.setCustomerStatus(CustomerRequestStatus.WAITING_APPROVAL);
        request.setFinalPrice(120);

        when(requestRepository.findByIdForUpdate(19)).thenReturn(Optional.of(request));
        when(partPaymentService.selectPayable(request, null))
                .thenThrow(new ApiException("لا توجد قطع معتمدة غير مدفوعة للدفع"));

        assertThrows(ApiException.class, () -> paymentIntentService.payFinalWithWallet(19, httpRequest));

        // لا يُخصم مبلغ التقرير كاملًا كما في السابق
        verifyNoInteractions(walletService);
        verify(paymentIntentRepository, never()).save(any(PaymentIntent.class));
        assertFalse(request.isFinalPaid());
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.WAITING_APPROVAL, request.getCustomerStatus());
    }

    @Test
    void rejectionDelegatesToPerPartRejectionWithoutSchedulingDelivery() {
        Customer customer = customer(8);
        CarServiceRequest request = new CarServiceRequest();
        request.setId(20);
        request.setCustomer(customer);
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        request.setCustomerStatus(CustomerRequestStatus.WAITING_APPROVAL);
        User technicianUser = new User();
        Employee technician = new Employee();
        technician.setUser(technicianUser);
        request.setAssignedTechnician(technician);

        RequestReport report = new RequestReport();
        report.setId(32);
        report.setRequest(request);
        report.setLatest(true);

        when(requestRepository.findById(20)).thenReturn(Optional.of(request));
        when(reportRepo.findByRequest_IdAndLatestTrue(20)).thenReturn(Optional.of(report));
        when(partRepository.findByReport_Id(32)).thenReturn(List.of());

        RejectReportDto dto = new RejectReportDto();
        dto.setCustomerNote("أحتاج توضيحاً عن تكلفة القطعة");

        assertDoesNotThrow(() -> requestApprovalService.reject(20, dto, customer));

        verify(partApprovalService).rejectRemaining(20, "أحتاج توضيحاً عن تكلفة القطعة", customer);
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.WAITING_APPROVAL, request.getCustomerStatus());
        assertNull(request.getDeliveryDate());
        assertNull(request.getDeliveryTime());
        assertFalse(Boolean.TRUE.equals(request.getCustomerSelectedDelivery()));
    }

    @Test
    void walletFailureDoesNotApproveOrMarkTheReportPaid() {
        Customer customer = customer(10);
        when(authService.getAuthenticatedUser(httpRequest)).thenReturn(customer.getUser());

        CarServiceRequest request = new CarServiceRequest();
        request.setId(22);
        request.setOrderNumber("ORD-22");
        request.setCustomer(customer);
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        request.setCustomerStatus(CustomerRequestStatus.WAITING_APPROVAL);

        RequestReport report = new RequestReport();
        report.setId(33);
        RequestApproval approval = new RequestApproval();
        approval.setReport(report);

        when(requestRepository.findByIdForUpdate(22)).thenReturn(Optional.of(request));
        when(partPaymentService.selectPayable(request, null)).thenReturn(new PartPaymentService.Payable(
                report, List.of(), new PartPaymentService.GroupAmount(43.48, 0, 6.52, 50.0), null));
        doThrow(new IllegalStateException("insufficient wallet balance"))
                .when(walletService).payFromWallet(eq(customer.getUser()), eq(5_000), anyString());

        assertThrows(IllegalStateException.class,
                () -> paymentIntentService.payFinalWithWallet(22, httpRequest));

        assertNull(approval.getApproved());
        assertFalse(request.isFinalPaid());
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.WAITING_APPROVAL, request.getCustomerStatus());
        verify(paymentIntentRepository, never()).save(any(PaymentIntent.class));
        verify(partPaymentService, never()).settle(any(), any());
    }

    @Test
    void deliveryAppointmentCanBeChosenOnlyAfterTechnicianStartsDelivery() {
        Customer customer = customer(9);
        CarServiceRequest request = new CarServiceRequest();
        request.setId(21);
        request.setCustomer(customer);
        request.setStaffStatus(StaffRequestStatus.DELIVERY_IN_PROGRESS);

        Location location = new Location();
        location.setId(5);
        when(requestRepository.findById(21)).thenReturn(Optional.of(request));
        when(warrantyRepository.findByRequestId(21)).thenReturn(Optional.empty());
        when(locationRepository.findById(5)).thenReturn(Optional.of(location));

        DeliveryRequestDto dto = new DeliveryRequestDto();
        dto.setLocationId(5);
        dto.setDeliveryDate(java.time.LocalDate.now().plusDays(2));
        dto.setDeliveryTime(java.time.LocalTime.of(10, 30));

        assertDoesNotThrow(() -> requestApprovalService.chooseDelivery(21, dto, customer));

        assertEquals(location, request.getDeliveryLocation());
        assertEquals(dto.getDeliveryDate(), request.getDeliveryDate());
        assertEquals(dto.getDeliveryTime(), request.getDeliveryTime());
        assertTrue(request.getCustomerSelectedDelivery());
        verify(appointmentService).validateAppointment(dto.getDeliveryDate(), dto.getDeliveryTime());
    }

    private Customer customer(Integer id) {
        User user = new User();
        user.setId(id);
        Customer customer = new Customer();
        customer.setId(id);
        customer.setUser(user);
        user.setCustomer(customer);
        return customer;
    }
}
