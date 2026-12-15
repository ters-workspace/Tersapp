package org.example.tears;

import jakarta.persistence.EntityManager;
import org.example.tears.Api.ApiException;
import org.example.tears.Enums.*;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * انتقالات الطلب عبر RequestWorkflowService.updateStatus مع RepairFlowService حقيقية:
 * الشراء قبل الإصلاح، فاتورة الإصلاح قبل «قيد الاختبار»، دورات الفحص، و«تم الانتهاء» لموظف التسعير.
 * حالة القطع (قرار/دفع) محاكاة عبر PartPaymentService.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RepairWorkflowGatesTest {

    private static final int REQUEST_ID = 12;
    private static final int TECHNICIAN_ID = 7;

    @Mock CarServiceRequestRepository requestRepo;
    @Mock EmployeeRepository employeeRepo;
    @Mock RequestNoteRepository noteRepo;
    @Mock RequestReportRepository reportRepo;
    @Mock RequestApprovalRepository approvalRepo;
    @Mock RequestStatusHistoryRepository historyRepo;
    @Mock WarrantyStatusHistoryRepository warrantyHistoryRepo;
    @Mock NotificationService notificationService;
    @Mock RequestImageRepository imageRepo;
    @Mock SocketService socketService;
    @Mock VehicleReceivingImageService receivingImageService;
    @Mock WarrantyRepository warrantyRepo;
    @Mock WarrantyService warrantyService;
    @Mock RequestApprovalService requestApprovalService;
    @Mock CarServiceRequestService carServiceRequestService;
    @Mock RequestQueryService requestQueryService;
    @Mock org.example.tears.Mapper.RequestMapper requestMapper;
    @Mock EntityManager entityManager;
    @Mock RepairReportService repairReportService;
    @Mock PartPaymentService partPaymentService;
    @Mock RepairCycleService cycleService;
    @Mock PricingCycleRepository pricingCycleRepo;

    @Mock org.example.tears.Service.RealtimeEventService realtimeEvents;


    @InjectMocks RequestWorkflowService workflowService;

    @TempDir Path invoiceDir;

    private final InMemoryRepairFlowStore store = new InMemoryRepairFlowStore();
    private RepairFlowService flow;
    private CarServiceRequest request;
    private Employee technician;
    private RequestReport report;

    @BeforeEach
    void setUp() {
        flow = new RepairFlowService(requestRepo, reportRepo, pricingCycleRepo, store.purchaseRepo(),
                store.repairRepo(), store.inspectionRepo(), store.invoiceRepo(), historyRepo,
                partPaymentService, cycleService, new InvoiceFileStorage(invoiceDir.toString()),
                new InvoiceAccessPolicy(""), notificationService);
        ReflectionTestUtils.setField(workflowService, "repairFlowService", flow);

        technician = new Employee();
        technician.setId(TECHNICIAN_ID);
        technician.setEmployeeRole(EmployeeRole.TECHNICIAN);
        User techUser = new User();
        techUser.setId(70);
        technician.setUser(techUser);

        User customerUser = new User();
        customerUser.setId(3);
        Customer customer = new Customer();
        customer.setId(3);
        customer.setUser(customerUser);

        request = new CarServiceRequest();
        request.setId(REQUEST_ID);
        request.setOrderNumber("ORD-12");
        request.setCustomer(customer);
        request.setAssignedTechnician(technician);
        request.setPricingStatus(PricingStatus.PRICED);

        report = new RequestReport();
        report.setId(30);
        report.setVersion(1);
        report.setSent(true);
        report.setRequest(request);

        when(requestRepo.findByIdForUpdate(REQUEST_ID)).thenAnswer(i -> Optional.of(request));
        when(requestRepo.findById(REQUEST_ID)).thenAnswer(i -> Optional.of(request));
        when(employeeRepo.findById(TECHNICIAN_ID)).thenAnswer(i -> Optional.of(technician));
        when(reportRepo.findByRequest_IdAndLatestTrue(REQUEST_ID)).thenAnswer(i -> Optional.of(report));
        when(approvalRepo.findByReport_Id(30)).thenReturn(Optional.of(new RequestApproval()));
    }

    // 1. الإصلاح المباشر ممنوع ما دامت في التقرير قطع معتمدة ومدفوعة لم تُشترَ
    @Test
    void repairCannotStartBeforePaidPartsArePurchased() {
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        states(state(PartDecision.APPROVED, PartPaymentStatus.PAID, false));

        ApiException e = assertThrows(ApiException.class, () -> move(StaffRequestStatus.REPAIRING));
        assertEquals(RepairFlowService.PURCHASE_REQUIRED_MESSAGE, e.getMessage());
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());

        // الإرسال للشراء ليس عبر تحديث الحالة العام
        assertThrows(ApiException.class, () -> move(StaffRequestStatus.PURCHASING));
    }

    // دورة جديدة رُفضت قطعها الجديدة كلها: لا شيء جديد للشراء، فيعود للإصلاح مباشرة
    @Test
    void repairStartsDirectlyWhenNothingNewNeedsPurchasing() {
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        states(state(PartDecision.APPROVED, PartPaymentStatus.PAID, true),
                state(PartDecision.REJECTED, PartPaymentStatus.UNPAID, false));

        move(StaffRequestStatus.REPAIRING);

        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        assertEquals(1, store.repairCycles.size());
    }

    // 3. بعد الشراء: البقاء في «جاري شراء القطع» حتى يكتمل الشراء بالفاتورة، ثم بدء الإصلاح
    @Test
    void purchasingMovesToRepairingOnlyAfterThePurchaseIsCompleted() {
        request.setStaffStatus(StaffRequestStatus.PURCHASING);
        PurchaseTask task = new PurchaseTask();
        task.setRequest(request);
        task.setReport(report);
        task.setSentAt(LocalDateTime.now());
        store.purchaseRepo().save(task);

        assertThrows(ApiException.class, () -> move(StaffRequestStatus.REPAIRING));
        assertEquals(StaffRequestStatus.PURCHASING, request.getStaffStatus());
        assertThrows(ApiException.class, () -> move(StaffRequestStatus.TESTING));

        task.setCompletedAt(LocalDateTime.now());
        move(StaffRequestStatus.REPAIRING);

        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.UNDER_REPAIR, request.getCustomerStatus());
        RepairCycle cycle = store.repairCycles.get(0);
        assertSame(task, cycle.getPurchaseTask());
        assertSame(report, cycle.getReport());
        assertTrue(cycle.isOpen());
    }

    // 4. لا انتقال إلى «قيد الاختبار» دون فاتورة إصلاح للدورة الحالية
    @Test
    void testingRequiresARepairInvoiceForTheCurrentRepairCycle() {
        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        RepairCycle cycle = flow.startRepairCycle(request, technician);

        ApiException e = assertThrows(ApiException.class, () -> move(StaffRequestStatus.TESTING));
        assertEquals(RepairFlowService.REPAIR_INVOICE_REQUIRED_MESSAGE, e.getMessage());
        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        assertTrue(cycle.isOpen());

        // فقط موظف الصيانة المسند يرفع فاتورة الإصلاح
        Employee other = new Employee();
        other.setId(8);
        other.setEmployeeRole(EmployeeRole.TECHNICIAN);
        assertThrows(ApiException.class, () -> flow.uploadRepairInvoice(REQUEST_ID, pdf("r"), null, other));

        flow.uploadRepairInvoice(REQUEST_ID, pdf("repair"), "تم الإصلاح", technician);
        assertThrows(ApiException.class, () -> flow.uploadRepairInvoice(REQUEST_ID, pdf("repair"), null, technician));
        move(StaffRequestStatus.TESTING);

        assertEquals(StaffRequestStatus.TESTING, request.getStaffStatus());
        assertEquals(RepairCycleEndReason.MOVED_TO_TESTING, cycle.getEndReason());
        assertSame(cycle, store.invoices.get(0).getRepairCycle());
        // لا فاتورة إصلاح خارج «جاري الإصلاح»
        assertThrows(ApiException.class, () -> flow.uploadRepairInvoice(REQUEST_ID, pdf("late"), null, technician));
    }

    // 13. طلب كان في «جاري الإصلاح» قبل هذه الميزة (بلا دورة إصلاح) مستثنى من فاتورة الإصلاح
    @Test
    void legacyRepairWithoutRepairCycleMovesToTesting() {
        request.setStaffStatus(StaffRequestStatus.REPAIRING);

        move(StaffRequestStatus.TESTING);

        assertEquals(StaffRequestStatus.TESTING, request.getStaffStatus());
        assertTrue(store.repairCycles.isEmpty());
    }

    // 7. ظهور مشاكل في «قيد الاختبار» → «جاري الفحص» بدورة فحص جديدة، والدورات السابقة محفوظة
    @Test
    void testFailureReturnsToInspectionWithANewInspectionCycle() {
        request.setStaffStatus(StaffRequestStatus.RECEIVED);
        move(StaffRequestStatus.INSPECTION_IN_PROGRESS);
        assertEquals(1, store.inspectionCycles.size());
        assertEquals(InspectionCycleTrigger.INITIAL, store.inspectionCycles.get(0).getTrigger());

        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        RepairCycle repair = flow.startRepairCycle(request, technician);
        flow.uploadRepairInvoice(REQUEST_ID, pdf("repair"), null, technician);
        move(StaffRequestStatus.TESTING);

        move(StaffRequestStatus.INSPECTION_IN_PROGRESS);

        assertEquals(StaffRequestStatus.INSPECTION_IN_PROGRESS, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.CAR_INSPECTION, request.getCustomerStatus());
        assertEquals(2, store.inspectionCycles.size());
        InspectionCycle first = store.inspectionCycles.get(0);
        InspectionCycle second = store.inspectionCycles.get(1);
        assertNotNull(first.getEndedAt());
        assertEquals(2, second.getCycleNumber());
        assertEquals(InspectionCycleTrigger.TEST_FAILED, second.getTrigger());
        assertNull(second.getEndedAt());
        // بيانات دورة الإصلاح السابقة وفاتورتها لم تتغير
        assertEquals(1, store.repairCycles.size());
        assertEquals(RepairCycleEndReason.MOVED_TO_TESTING, repair.getEndReason());
        assertEquals(1, store.invoices.size());
    }

    @Test
    void legacyTestFailureBackfillsTheFirstInspectionCycle() {
        request.setStaffStatus(StaffRequestStatus.TESTING);

        move(StaffRequestStatus.INSPECTION_IN_PROGRESS);

        assertEquals(2, store.inspectionCycles.size());
        assertEquals(InspectionCycleTrigger.INITIAL, store.inspectionCycles.get(0).getTrigger());
        assertEquals(InspectionCycleTrigger.TEST_FAILED, store.inspectionCycles.get(1).getTrigger());
    }

    // 8 + 11. لا مشاكل → «جاري التسليم»، وموظف التسعير يرى «تم الانتهاء» دون تسليم الطلب
    @Test
    void noIssuesMovesToDeliveryAndMarksThePricingTaskDone() {
        request.setStaffStatus(StaffRequestStatus.TESTING);
        request.setPricingStatus(PricingStatus.PRICED);

        move(StaffRequestStatus.DELIVERY_IN_PROGRESS);

        assertEquals(StaffRequestStatus.DELIVERY_IN_PROGRESS, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.READY_FOR_DELIVERY, request.getCustomerStatus());
        assertEquals(PricingStatus.DUNE, request.getPricingStatus());
        assertNotEquals(WorkflowStage.DELIVERED, request.getStage());
    }

    @Test
    void pricingTaskIsNotMarkedDoneUnlessPriced() {
        request.setStaffStatus(StaffRequestStatus.TESTING);
        request.setPricingStatus(PricingStatus.PURCHASING);

        move(StaffRequestStatus.DELIVERY_IN_PROGRESS);

        assertEquals(PricingStatus.PURCHASING, request.getPricingStatus());
    }

    // ===== helpers =====

    private void move(StaffRequestStatus status) {
        workflowService.updateStatus(REQUEST_ID, status, TECHNICIAN_ID, null);
    }

    private void states(PartPaymentService.PartState... states) {
        when(partPaymentService.partStates(any())).thenReturn(List.of(states));
    }

    private PartPaymentService.PartState state(PartDecision decision, PartPaymentStatus payment, boolean carried) {
        RequestPart part = new RequestPart();
        part.setId(100 + (int) (Math.random() * 1000));
        part.setName("Part");
        return new PartPaymentService.PartState(part, null, decision, carried, payment,
                payment == PartPaymentStatus.PAID ? LocalDateTime.now() : null);
    }

    private MockMultipartFile pdf(String content) {
        return new MockMultipartFile("file", content + ".pdf", "application/pdf", content.getBytes());
    }
}
