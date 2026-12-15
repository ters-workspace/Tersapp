package org.example.tears;

import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Enums.*;
import org.example.tears.Mapper.PricingRequestMapper;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * دورة القطع والتسعير والتقارير:
 * فحص -> تسجيل القطع (الفني) -> إرسال للتسعير -> تسعير (المسعّر فقط) -> REPORT_WRITING
 * -> مراجعة الفني -> إنشاء تقرير بإصدار مرتبط بدورة التسعير -> إرسال للعميل.
 *
 * الخدمات حقيقية؛ المستودعات محاكاة بقوائم في الذاكرة حتى تكون النتائج مبنية على ما حُفظ فعلًا.
 */
class PartsPricingReportCycleTest {

    private static final int REQUEST_ID = 40;

    // ===== مخزن في الذاكرة =====
    private final List<RequestPart> parts = new ArrayList<>();
    private final List<RequestPartChange> partChanges = new ArrayList<>();
    private final List<PricingCycle> cycles = new ArrayList<>();
    private final List<RequestReport> reports = new ArrayList<>();
    private final List<RequestApproval> approvals = new ArrayList<>();
    private final List<RequestStatusHistory> statusHistory = new ArrayList<>();
    private final AtomicInteger ids = new AtomicInteger(100);

    private CarServiceRequestRepository requestRepo;
    private NotificationService notificationService;

    private PartsService partsService;
    private PricingAssignmentService assignmentService;
    private RequestPricingService pricingService;
    private RepairReportService reportService;

    private CarServiceRequest request;
    private Employee technician;
    private Employee otherTechnician;
    private Employee pricer;
    private Customer customer;

    @BeforeEach
    void setUp() {
        technician = employee(7, EmployeeRole.TECHNICIAN);
        otherTechnician = employee(8, EmployeeRole.TECHNICIAN);
        pricer = employee(20, EmployeeRole.PRICING);

        User customerUser = new User();
        customerUser.setId(1);
        customer = new Customer();
        customer.setId(3);
        customer.setUser(customerUser);

        request = new CarServiceRequest();
        request.setId(REQUEST_ID);
        request.setOrderNumber("T-40");
        request.setCustomer(customer);
        request.setAssignedTechnician(technician);
        request.setStaffStatus(StaffRequestStatus.INSPECTION_IN_PROGRESS);
        request.setCustomerStatus(CustomerRequestStatus.CAR_INSPECTION);
        request.setPricingStatus(PricingStatus.NEW);
        // تاريخ ثابت قبل سياسة «الأجور لكل وحدة» (2026-12-10): المبالغ المتوقعة هنا بالأجور كما هي للسطر
        request.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 0));

        requestRepo = mock(CarServiceRequestRepository.class);
        when(requestRepo.findById(REQUEST_ID)).thenAnswer(i -> Optional.of(request));
        when(requestRepo.findByIdForUpdate(REQUEST_ID)).thenAnswer(i -> Optional.of(request));
        when(requestRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(requestRepo.countByAssignedPricingEmployee_IdAndPricingStatusIn(anyInt(), any())).thenReturn(0L);

        RequestPartRepository partRepo = partRepository();
        RequestPartChangeRepository changeRepo = partChangeRepository();
        PricingCycleRepository cycleRepo = cycleRepository();
        RequestReportRepository reportRepo = reportRepository();
        RequestApprovalRepository approvalRepo = approvalRepository();
        RequestStatusHistoryRepository historyRepo = mock(RequestStatusHistoryRepository.class);
        when(historyRepo.save(any())).thenAnswer(i -> {
            statusHistory.add(i.getArgument(0));
            return i.getArgument(0);
        });

        EmployeeRepository employeeRepo = mock(EmployeeRepository.class);
        when(employeeRepo.findPricingEmployeesForUpdate(eq(EmployeeRole.PRICING), any(), eq(UserStatus.ACTIVE)))
                .thenReturn(List.of(pricer));

        notificationService = mock(NotificationService.class);
        SocketService sockets = mock(SocketService.class);
        RequestMapper requestMapper = mock(RequestMapper.class);
        PricingRequestMapper pricingMapper = mock(PricingRequestMapper.class);

        RepairCycleService cycleService = new RepairCycleService(
                partRepo, changeRepo, cycleRepo, reportRepo, approvalRepo,
                mock(PaymentIntentPartRepository.class), mock(PaymentIntentRepository.class));

        partsService = new PartsService(partRepo, requestRepo, requestMapper, pricingMapper,
                sockets, mock(RequestNoteRepository.class), cycleService, historyRepo, mock(RepairFlowService.class));

        assignmentService = new PricingAssignmentService(employeeRepo, requestRepo, historyRepo,
                sockets, notificationService, mock(RequestQueryService.class), requestMapper,
                partsService, cycleService, cycleRepo, mock(InspectionCycleRepository.class));
        ReflectionTestUtils.setField(assignmentService, "baseCapacity", 10);
        ReflectionTestUtils.setField(assignmentService, "capacityIncrement", 5);
        ReflectionTestUtils.setField(assignmentService, "busyThreshold", 8);

        pricingService = new RequestPricingService(requestRepo, partRepo, historyRepo,
                notificationService, reportRepo, mock(RequestNoteRepository.class), approvalRepo,
                sockets, mock(CarServiceRequestService.class), pricingMapper, requestMapper,
                cycleService, cycleRepo);

        reportService = new RepairReportService(requestRepo, reportRepo, partRepo, approvalRepo,
                cycleRepo, cycleService, partsService, notificationService, sockets, requestMapper);
    }

    // =====================================================================
    // 1. تسجيل القطع بعد انتهاء الفحص
    // =====================================================================

    @Test
    void technicianRegistersPartsAfterInspection() {
        addParts(part("Brake pads", 2, 50));

        assertEquals(StaffRequestStatus.PARTS_REGISTERING, request.getStaffStatus());
        assertEquals(1, workingParts().size());
        assertFalse(workingParts().get(0).getPriced());
        assertEquals(PartChangeAction.ADDED, partChanges.get(0).getAction());
        assertEquals(StaffRequestStatus.INSPECTION_IN_PROGRESS, statusHistory.get(0).getPreviousStaffStatus());
        assertEquals(StaffRequestStatus.PARTS_REGISTERING, statusHistory.get(0).getStaffStatus());
    }

    @Test
    void partsCannotBeRegisteredBeforeInspection() {
        for (StaffRequestStatus status : List.of(StaffRequestStatus.NEW, StaffRequestStatus.RECEIVED,
                StaffRequestStatus.PRICING, StaffRequestStatus.DELIVERED)) {
            request.setStaffStatus(status);
            assertThrows(ApiException.class, () -> addParts(part("Brake pads", 1, 50)), status.name());
        }
        assertTrue(parts.isEmpty());
    }

    @Test
    void technicianCannotPriceNewParts() {
        PartDto withPrice = part("Brake pads", 1, 50);
        withPrice.setFinalPrice(300);
        assertThrows(ApiException.class, () -> addParts(withPrice));
        assertTrue(parts.isEmpty());
    }

    // =====================================================================
    // 2. تعديل القطع قبل موافقة العميل
    // =====================================================================

    @Test
    void technicianEditsQuantityAndDetailsWhileRegisteringButNotPrice() {
        addParts(part("Brake pads", 2, 50));
        RequestPart working = workingParts().get(0);

        PartDto edit = part("Brake pads (front)", 4, 80);
        partsService.updatePart(REQUEST_ID, working.getId(), edit, technician);
        assertEquals(4, working.getQuantity());
        assertEquals("Brake pads (front)", working.getName());

        PartDto priceEdit = part("Brake pads (front)", 4, 80);
        priceEdit.setFinalPrice(100);
        assertThrows(ApiException.class,
                () -> partsService.updatePart(REQUEST_ID, working.getId(), priceEdit, technician));
        assertNull(working.getFinalPrice());
        assertTrue(partChanges.stream().anyMatch(c -> c.getAction() == PartChangeAction.UPDATED
                && c.getOldValue().contains("quantity=2") && c.getNewValue().contains("quantity=4")));
    }

    @Test
    void technicianDeletesWorkingPartAndDeletionIsRecorded() {
        addParts(part("Brake pads", 2, 50), part("Oil filter", 1, 20));
        Integer id = workingParts().get(1).getId();

        partsService.deletePart(REQUEST_ID, id, technician);

        assertEquals(1, workingParts().size());
        assertTrue(partChanges.stream().anyMatch(c -> c.getAction() == PartChangeAction.DELETED
                && id.equals(c.getPartId()) && c.getOldValue().contains("Oil filter")));
    }

    @Test
    void technicianEditsPricesDuringReviewAfterPricing() {
        pricedAndBackToTechnician(150);
        RequestPart working = workingParts().get(0);

        PartDto review = part("Brake pads", 3, 60);
        review.setFinalPrice(140);
        partsService.updatePart(REQUEST_ID, working.getId(), review, technician);

        assertEquals(140, working.getFinalPrice());
        assertEquals(3, working.getQuantity());
        assertTrue(working.getPriced());
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
    }

    @Test
    void editsAreBlockedAfterCustomerApprovesTheReport() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);
        approvals.get(0).setApproved(true);

        RequestPart working = workingParts().get(0);
        assertThrows(ApiException.class, () -> partsService.updatePart(
                REQUEST_ID, working.getId(), part("Brake pads", 9, 60), technician));
        assertThrows(ApiException.class, () -> partsService.deletePart(REQUEST_ID, working.getId(), technician));
        assertThrows(ApiException.class, () -> reportService.createReport(REQUEST_ID, technician));
        assertThrows(ApiException.class, () -> assignmentService.sendToPricing(REQUEST_ID, technician));
    }

    @Test
    void reportSnapshotPartsCannotBeEditedOrPriced() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);
        RequestPart snapshot = parts.stream().filter(p -> p.getReport() != null).findFirst().orElseThrow();

        assertThrows(ApiException.class, () -> partsService.updatePart(
                REQUEST_ID, snapshot.getId(), part("Changed", 9, 60), technician));
        assertThrows(ApiException.class, () -> partsService.deletePart(REQUEST_ID, snapshot.getId(), technician));
        assertEquals("Brake pads", snapshot.getName());
    }

    // =====================================================================
    // 3 و 4. الإرسال للتسعير، والمسعّر يسعّر فقط
    // =====================================================================

    @Test
    void sendingToPricingOpensAPricingCycle() {
        addParts(part("Brake pads", 2, 50));
        sendToPricing();

        assertEquals(StaffRequestStatus.PRICING, request.getStaffStatus());
        assertEquals(PricingStatus.NEW, request.getPricingStatus());
        assertEquals(pricer, request.getAssignedPricingEmployee());
        assertEquals(1, cycles.size());
        assertEquals(1, cycles.get(0).getCycleNumber());
        assertEquals(PricingCycleStatus.SENT, cycles.get(0).getStatus());
        assertEquals(technician, cycles.get(0).getTechnician());
        assertEquals(pricer, cycles.get(0).getPricingEmployee());
    }

    @Test
    void pricerOnlySetsPricesAndCannotEditPartDetails() {
        addParts(part("Brake pads", 2, 50));
        sendToPricing();
        pricingService.startPricing(REQUEST_ID, pricer);
        assertEquals(PricingCycleStatus.IN_PROGRESS, cycles.get(0).getStatus());

        RequestPart working = workingParts().get(0);
        price(working, 150);

        assertEquals(150, working.getFinalPrice());
        assertEquals(2, working.getQuantity());
        assertEquals(50, working.getLaborCost());
        assertTrue(partChanges.stream().anyMatch(c -> c.getAction() == PartChangeAction.PRICED
                && "PRICING".equals(c.getChangedByRole())));

        // المسعّر لا يضيف ولا يعدّل ولا يحذف القطع
        assertThrows(ApiException.class, () -> partsService.updatePart(
                REQUEST_ID, working.getId(), part("Other", 9, 1), pricer));
        assertThrows(ApiException.class, () -> partsService.deletePart(REQUEST_ID, working.getId(), pricer));
    }

    @Test
    void onlyTheAssignedPricerCanPriceAndNegativePricesAreRejected() {
        addParts(part("Brake pads", 2, 50));
        sendToPricing();
        assertThrows(ApiException.class, () -> pricingService.startPricing(REQUEST_ID, technician));
        pricingService.startPricing(REQUEST_ID, pricer);

        Employee otherPricer = employee(21, EmployeeRole.PRICING);
        RequestPart working = workingParts().get(0);
        assertThrows(ApiException.class, () -> pricingService.pricingRequest(
                REQUEST_ID, pricingDto(working.getId(), 100), otherPricer));
        assertThrows(ApiException.class, () -> pricingService.pricingRequest(
                REQUEST_ID, pricingDto(working.getId(), -1), pricer));
        assertNull(working.getFinalPrice());
    }

    // =====================================================================
    // 5. بعد التسعير يعود الطلب لموظف الصيانة بحالة إرفاق التقرير
    // =====================================================================

    @Test
    void finishingPricingReturnsRequestToTechnicianWithoutCreatingAReport() {
        addParts(part("Brake pads", 2, 50));
        sendToPricing();
        pricingService.startPricing(REQUEST_ID, pricer);
        assertThrows(ApiException.class, () -> pricingService.finishPricing(REQUEST_ID, pricer));

        price(workingParts().get(0), 150);
        pricingService.finishPricing(REQUEST_ID, pricer);

        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertEquals(PricingStatus.PRICED, request.getPricingStatus());
        assertEquals(technician, request.getCurrentEmployee());
        assertEquals(PricingCycleStatus.PRICED, cycles.get(0).getStatus());
        assertNotNull(cycles.get(0).getPricedAt());
        // موظف التسعير لا ينشئ تقريرًا ولا يُشعر العميل
        assertTrue(reports.isEmpty());
        assertTrue(approvals.isEmpty());
        verify(notificationService, never()).sendForRequest(eq(customer.getUser()), any(), any(), any(), any(),
                any(), any(), any(), any());
        verify(notificationService, never()).send(eq(customer.getUser()), any(), any(), any(), any(),
                any(), any(), any(), any());
        verify(notificationService).sendForRequest(eq(technician.getUser()), any(), any(), any(), any(),
                any(), eq("Parts pricing completed"), any(), any());
    }

    // =====================================================================
    // 6 و 7 و 8. مراجعة الفني، إنشاء التقرير وإرساله، رقم الإصدار والربط بالدورة
    // =====================================================================

    @Test
    void technicianCreatesVersionedReportLinkedToPricingCycle() {
        pricedAndBackToTechnician(150);

        RepairReportDto dto = reportService.createReport(REQUEST_ID, technician);

        assertEquals(1, dto.getVersion());
        assertEquals(cycles.get(0).getId(), dto.getPricingCycleId());
        assertEquals(1, dto.getPricingCycleNumber());
        assertEquals(technician.getId(), dto.getCreatedById());
        assertFalse(dto.isSent());
        // 2 × 150 + 50 = 350 ، ضريبة 15% = 52.5
        assertEquals(350.0, dto.getSubtotal());
        assertEquals(52.5, dto.getVatAmount());
        assertEquals(402.5, dto.getGrandTotal());
        assertEquals(1, dto.getParts().size());
        assertEquals(1, approvals.size());
        assertNull(approvals.get(0).getApproved());
        // التقرير غير المرسل لا يظهر للعميل
        assertFalse(RepairCycleService.isVisibleToCustomer(reports.get(0)));
    }

    @Test
    void pricerCannotCreateOrSendTheReport() {
        pricedAndBackToTechnician(150);
        assertThrows(ApiException.class, () -> reportService.createReport(REQUEST_ID, pricer));
        reportService.createReport(REQUEST_ID, technician);
        assertThrows(ApiException.class, () -> reportService.sendLatestReport(REQUEST_ID, pricer));
    }

    @Test
    void reportCannotBeCreatedBeforePricingFinishes() {
        addParts(part("Brake pads", 2, 50));
        assertThrows(ApiException.class, () -> reportService.createReport(REQUEST_ID, technician));
        sendToPricing();
        assertThrows(ApiException.class, () -> reportService.createReport(REQUEST_ID, technician));
        assertTrue(reports.isEmpty());
    }

    @Test
    void technicianSendsReportToCustomer() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);

        reportService.sendLatestReport(REQUEST_ID, technician);

        RequestReport report = reports.get(0);
        assertTrue(report.isSent());
        assertNotNull(report.getSentAt());
        assertEquals(technician, report.getSentBy());
        assertEquals(CustomerRequestStatus.WAITING_APPROVAL, request.getCustomerStatus());
        assertTrue(RepairCycleService.isVisibleToCustomer(report));
        // Figma «نحتاج موافقتك» (النوع QUOTATION_SENT) مرة واحدة لكل إصدار تقرير
        verify(notificationService).notifyRequestCustomer(eq(request), eq(NotificationTemplate.EXTRA_COST_APPROVAL),
                any(), eq("REPORT_SENT:" + report.getId()));
        assertThrows(ApiException.class, () -> reportService.sendLatestReport(REQUEST_ID, technician));
    }

    @Test
    void duplicateReportWithoutChangesIsRejected() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);
        assertThrows(ApiException.class, () -> reportService.createReport(REQUEST_ID, technician));
        assertEquals(1, reports.size());
    }

    // =====================================================================
    // 9 و 10. لا استبدال ولا حذف للتقارير، والحفاظ على التاريخ
    // =====================================================================

    @Test
    void editingAfterSendingCreatesNewVersionAndKeepsTheOldReportIntact() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);
        RequestReport v1 = reports.get(0);

        PartDto review = part("Brake pads", 2, 50);
        review.setFinalPrice(120);
        partsService.updatePart(REQUEST_ID, workingParts().get(0).getId(), review, technician);

        RepairReportDto v2 = reportService.createReport(REQUEST_ID, technician);

        assertEquals(2, reports.size());
        assertEquals(2, v2.getVersion());
        assertFalse(v1.getLatest());
        assertTrue(v1.isSent());
        assertEquals(402.5, v1.getGrandTotal());
        assertEquals(150, snapshotOf(v1).get(0).getFinalPrice());
        assertEquals(120, snapshotOf(reports.get(1)).get(0).getFinalPrice());
        // آخر إصدار مرسل يبقى هو ما يراه العميل حتى يُرسل الجديد
        assertFalse(RepairCycleService.isVisibleToCustomer(reports.get(1)));
        assertTrue(RepairCycleService.isVisibleToCustomer(v1));
        // لا تكرار لقطع العمل بسبب النسخ
        assertEquals(1, workingParts().size());
        assertEquals(1, partsService.getParts(REQUEST_ID, technician).getParts().size());
    }

    @Test
    void staleReportCannotBeSentAfterPartsChange() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);
        reports.get(0).setCreatedAt(LocalDateTime.now().minusMinutes(1));

        partsService.updatePart(REQUEST_ID, workingParts().get(0).getId(), part("Brake pads", 5, 50), technician);

        assertThrows(ApiException.class, () -> reportService.sendLatestReport(REQUEST_ID, technician));
        assertFalse(reports.get(0).isSent());
    }

    @Test
    void newUnpricedPartRequiresANewPricingCycleAndTheReportLinksToIt() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);

        addParts(part("Oil filter", 1, 20));
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertThrows(ApiException.class, () -> reportService.createReport(REQUEST_ID, technician));

        sendToPricing();
        assertEquals(2, cycles.size());
        pricingService.startPricing(REQUEST_ID, pricer);
        price(workingParts().get(1), 30);
        pricingService.finishPricing(REQUEST_ID, pricer);

        RepairReportDto v2 = reportService.createReport(REQUEST_ID, technician);
        assertEquals(2, v2.getVersion());
        assertEquals(2, v2.getPricingCycleNumber());
        assertEquals(2, v2.getParts().size());
        assertEquals(1, snapshotOf(reports.get(0)).size());
        assertSame(cycles.get(0), reports.get(0).getPricingCycle());
    }

    @Test
    void historyListsEveryVersionCycleAndPartChange() {
        pricedAndBackToTechnician(150);
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);
        PartDto review = part("Brake pads", 2, 50);
        review.setFinalPrice(120);
        partsService.updatePart(REQUEST_ID, workingParts().get(0).getId(), review, technician);
        reportService.createReport(REQUEST_ID, technician);

        List<RepairReportDto> history = reportService.getReportHistory(REQUEST_ID, technician);
        assertEquals(List.of(1, 2), history.stream().map(RepairReportDto::getVersion).toList());
        assertTrue(history.get(0).isSent());
        assertFalse(history.get(1).isSent());

        assertEquals(1, reportService.getPricingCycles(REQUEST_ID, technician).size());

        List<PartChangeDto> changes = reportService.getPartHistory(REQUEST_ID, technician);
        assertEquals(List.of(PartChangeAction.ADDED, PartChangeAction.PRICED, PartChangeAction.UPDATED),
                changes.stream().map(PartChangeDto::getAction).toList());
        assertEquals(1, changes.get(2).getPricingCycleNumber());
    }

    @Test
    void unassignedTechnicianIsRejectedEverywhere() {
        pricedAndBackToTechnician(150);
        Integer partId = workingParts().get(0).getId();

        assertThrows(ApiException.class, () -> partsService.updatePart(
                REQUEST_ID, partId, part("X", 1, 1), otherTechnician));
        assertThrows(ApiException.class, () -> reportService.createReport(REQUEST_ID, otherTechnician));
        reportService.createReport(REQUEST_ID, technician);
        assertThrows(ApiException.class, () -> reportService.sendLatestReport(REQUEST_ID, otherTechnician));
        assertThrows(ApiException.class, () -> reportService.getReportHistory(REQUEST_ID, otherTechnician));
        assertThrows(ApiException.class, () -> reportService.getPartHistory(REQUEST_ID, otherTechnician));
    }

    @Test
    void legacyRequestPricedBeforeCyclesExistGetsACycleWhenReportIsCreated() {
        addParts(part("Brake pads", 2, 50));
        RequestPart working = workingParts().get(0);
        working.setFinalPrice(150);
        working.setPriced(true);
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        request.setPricingStatus(PricingStatus.PRICED);
        request.setAssignedPricingEmployee(pricer);

        RepairReportDto dto = reportService.createReport(REQUEST_ID, technician);

        assertEquals(1, cycles.size());
        assertEquals(PricingCycleStatus.PRICED, cycles.get(0).getStatus());
        assertEquals(dto.getPricingCycleId(), cycles.get(0).getId());
    }

    @Test
    void legacyReportsWithoutCycleStayVisibleToCustomer() {
        RequestReport legacy = new RequestReport();
        legacy.setSent(false);
        assertTrue(RepairCycleService.isVisibleToCustomer(legacy));
    }

    // =====================================================================
    // helpers
    // =====================================================================

    private void pricedAndBackToTechnician(int unitPrice) {
        addParts(part("Brake pads", 2, 50));
        sendToPricing();
        pricingService.startPricing(REQUEST_ID, pricer);
        price(workingParts().get(0), unitPrice);
        pricingService.finishPricing(REQUEST_ID, pricer);
    }

    private void addParts(PartDto... rows) {
        AddPartsDto dto = new AddPartsDto();
        dto.setGeneralNote("صوت احتكاك عند الضغط على الفرامل");
        dto.setParts(new ArrayList<>(List.of(rows)));
        partsService.addParts(REQUEST_ID, dto, technician);
    }

    private void sendToPricing() {
        assignmentService.selectPricingEmployee(REQUEST_ID, pricer.getId(), technician);
        assignmentService.sendToPricing(REQUEST_ID, technician);
    }

    private void price(RequestPart part, int unitPrice) {
        pricingService.pricingRequest(REQUEST_ID, pricingDto(part.getId(), unitPrice), pricer);
    }

    private PricingRequestDto pricingDto(Integer partId, int unitPrice) {
        PricingPartDto row = new PricingPartDto();
        row.setPartId(partId);
        row.setFinalPrice(unitPrice);
        PricingRequestDto dto = new PricingRequestDto();
        dto.setParts(List.of(row));
        return dto;
    }

    private PartDto part(String name, int quantity, int labor) {
        PartDto dto = new PartDto();
        dto.setName(name);
        dto.setType("PART");
        dto.setQuantity(quantity);
        dto.setLaborCost(labor);
        dto.setNotes("ملاحظة القطعة للاختبار");
        return dto;
    }

    private List<RequestPart> workingParts() {
        return parts.stream().filter(p -> p.getReport() == null).toList();
    }

    private List<RequestPart> snapshotOf(RequestReport report) {
        return parts.stream().filter(p -> p.getReport() == report).toList();
    }

    private Employee employee(int id, EmployeeRole role) {
        User user = new User();
        user.setId(1000 + id);
        user.setFullName("Employee " + id);
        Employee e = new Employee();
        e.setId(id);
        e.setEmployeeRole(role);
        e.setCity(EmployeeCity.JEDDAH);
        e.setUser(user);
        return e;
    }

    // ===== مستودعات في الذاكرة =====

    private RequestPartRepository partRepository() {
        RequestPartRepository repo = mock(RequestPartRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            RequestPart p = i.getArgument(0);
            if (p.getId() == null) {
                p.setId(ids.incrementAndGet());
                parts.add(p);
            }
            return p;
        });
        when(repo.findById(anyInt())).thenAnswer(i -> parts.stream()
                .filter(p -> p.getId().equals(i.getArgument(0))).findFirst());
        doAnswer(i -> parts.removeIf(p -> p == i.getArgument(0))).when(repo).delete(any());
        when(repo.findByRequest_IdAndReportIsNullOrderByIdAsc(anyInt())).thenAnswer(i -> parts.stream()
                .filter(p -> p.getRequest().getId().equals(i.getArgument(0)) && p.getReport() == null)
                .toList());
        when(repo.findByReport_Id(anyInt())).thenAnswer(i -> parts.stream()
                .filter(p -> p.getReport() != null && p.getReport().getId().equals(i.getArgument(0)))
                .toList());
        when(repo.findByRequestId(anyInt())).thenAnswer(i -> parts.stream()
                .filter(p -> p.getRequest().getId().equals(i.getArgument(0))).toList());
        return repo;
    }

    private RequestPartChangeRepository partChangeRepository() {
        RequestPartChangeRepository repo = mock(RequestPartChangeRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            RequestPartChange c = i.getArgument(0);
            c.setId(ids.incrementAndGet());
            partChanges.add(c);
            return c;
        });
        when(repo.findByRequest_IdOrderByChangedAtAscIdAsc(anyInt())).thenAnswer(i -> partChanges.stream()
                .filter(c -> c.getRequest().getId().equals(i.getArgument(0))).toList());
        when(repo.existsByRequest_IdAndChangedAtAfter(anyInt(), any())).thenAnswer(i -> partChanges.stream()
                .anyMatch(c -> c.getRequest().getId().equals(i.getArgument(0))
                        && c.getChangedAt().isAfter(i.getArgument(1))));
        when(repo.existsByRequest_IdAndChangedAtAfterAndActionIn(anyInt(), any(), any())).thenAnswer(i -> partChanges.stream()
                .anyMatch(c -> c.getRequest().getId().equals(i.getArgument(0))
                        && c.getChangedAt().isAfter(i.getArgument(1))
                        && ((Collection<?>) i.getArgument(2)).contains(c.getAction())));
        return repo;
    }

    private PricingCycleRepository cycleRepository() {
        PricingCycleRepository repo = mock(PricingCycleRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            PricingCycle c = i.getArgument(0);
            if (c.getId() == null) {
                c.setId(ids.incrementAndGet());
                cycles.add(c);
            }
            return c;
        });
        when(repo.findTopByRequest_IdOrderByCycleNumberDesc(anyInt())).thenAnswer(i -> cycles.stream()
                .filter(c -> c.getRequest().getId().equals(i.getArgument(0)))
                .max(Comparator.comparing(PricingCycle::getCycleNumber)));
        when(repo.findByRequest_IdOrderByCycleNumberAsc(anyInt())).thenAnswer(i -> cycles.stream()
                .filter(c -> c.getRequest().getId().equals(i.getArgument(0)))
                .sorted(Comparator.comparing(PricingCycle::getCycleNumber)).toList());
        return repo;
    }

    private RequestReportRepository reportRepository() {
        RequestReportRepository repo = mock(RequestReportRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            RequestReport r = i.getArgument(0);
            if (r.getId() == null) {
                r.setId(ids.incrementAndGet());
                reports.add(r);
            }
            return r;
        });
        when(repo.findByRequest_IdAndLatestTrue(anyInt())).thenAnswer(i -> reports.stream()
                .filter(r -> r.getRequest().getId().equals(i.getArgument(0)) && Boolean.TRUE.equals(r.getLatest()))
                .findFirst());
        when(repo.findTopByRequest_IdOrderByVersionDesc(anyInt())).thenAnswer(i -> reports.stream()
                .filter(r -> r.getRequest().getId().equals(i.getArgument(0)))
                .max(Comparator.comparing(RequestReport::getVersion)));
        when(repo.findTopByRequest_IdAndSentTrueOrderByVersionDesc(anyInt())).thenAnswer(i -> reports.stream()
                .filter(r -> r.getRequest().getId().equals(i.getArgument(0)) && r.isSent())
                .max(Comparator.comparing(RequestReport::getVersion)));
        when(repo.findByRequest_IdOrderByCreatedAtAsc(anyInt())).thenAnswer(i -> reports.stream()
                .filter(r -> r.getRequest().getId().equals(i.getArgument(0))).toList());
        return repo;
    }

    private RequestApprovalRepository approvalRepository() {
        RequestApprovalRepository repo = mock(RequestApprovalRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            RequestApproval a = i.getArgument(0);
            if (a.getId() == null) {
                a.setId(ids.incrementAndGet());
                approvals.add(a);
            }
            return a;
        });
        when(repo.findByReport_Id(anyInt())).thenAnswer(i -> approvals.stream()
                .filter(a -> a.getReport().getId().equals(i.getArgument(0))).findFirst());
        when(repo.findByReport_IdIn(anyList())).thenAnswer(i -> {
            List<Integer> idsIn = i.getArgument(0);
            return approvals.stream().filter(a -> idsIn.contains(a.getReport().getId())).toList();
        });
        return repo;
    }
}
