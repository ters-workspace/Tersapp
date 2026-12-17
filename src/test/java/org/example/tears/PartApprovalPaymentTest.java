package org.example.tears;

import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * موافقة العميل لكل قطعة والدفع للقطع المعتمدة فقط، مع ربط القرارات والمدفوعات بالإصدارات ودورات التسعير.
 *
 * الخدمات حقيقية (القطع، التسعير، التقارير، القرارات، الدفع)؛ المستودعات قوائم في الذاكرة،
 * ومزود الدفع Moyasar محاكى عبر RestTemplate. قيد التفرد settled_part_id محاكى في مستودع عناصر الدفع.
 *
 * التقرير الأساسي: A = Brake pads (2 × 150 + أجور 50 = 350)، B = Oil filter (1 × 80 + أجور 20 = 100).
 */
class PartApprovalPaymentTest {

    private static final int REQUEST_ID = 40;
    private static final int OTHER_REQUEST_ID = 41;

    // ===== مخزن في الذاكرة =====
    private final List<RequestPart> parts = new ArrayList<>();
    private final List<RequestPartChange> partChanges = new ArrayList<>();
    private final List<PricingCycle> cycles = new ArrayList<>();
    private final List<RequestReport> reports = new ArrayList<>();
    private final List<RequestApproval> approvals = new ArrayList<>();
    private final List<RequestPartDecision> decisions = new ArrayList<>();
    private final List<PaymentIntent> intents = new ArrayList<>();
    private final List<PaymentIntentPart> items = new ArrayList<>();
    private final AtomicInteger ids = new AtomicInteger(100);

    private PartsService partsService;
    private PricingAssignmentService assignmentService;
    private RequestPricingService pricingService;
    private RepairReportService reportService;
    private PartApprovalService approvalService;
    private PaymentIntentService paymentService;
    private WalletService walletService;
    private CouponService coupons;
    private AuthService authService;
    private RestTemplate moyasar;
    private HttpServletRequest http;
    private HttpServletRequest otherHttp;

    // الشراء والفواتير ودورات الإصلاح/الفحص (حقيقية فوق مخزن في الذاكرة)
    private final InMemoryRepairFlowStore flowStore = new InMemoryRepairFlowStore();
    private RepairFlowService flow;
    private NotificationService notifications;
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path invoiceDir;

    private CarServiceRequest request;
    private CarServiceRequest otherRequest;
    private Employee technician;
    private Employee pricer;
    private Customer customer;
    private Customer otherCustomer;

    @BeforeEach
    void setUp() {
        technician = employee(7, EmployeeRole.TECHNICIAN);
        pricer = employee(20, EmployeeRole.PRICING);
        customer = customer(3);
        otherCustomer = customer(4);

        request = newRequest(REQUEST_ID, customer);
        otherRequest = newRequest(OTHER_REQUEST_ID, otherCustomer);

        CarServiceRequestRepository requestRepo = mock(CarServiceRequestRepository.class);
        when(requestRepo.findById(anyInt())).thenAnswer(i -> requestById(i.getArgument(0)));
        when(requestRepo.findByIdForUpdate(anyInt())).thenAnswer(i -> requestById(i.getArgument(0)));
        when(requestRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(requestRepo.countByAssignedPricingEmployee_IdAndPricingStatusIn(anyInt(), any())).thenReturn(0L);

        RequestPartRepository partRepo = partRepository();
        RequestPartChangeRepository changeRepo = partChangeRepository();
        PricingCycleRepository cycleRepo = cycleRepository();
        RequestReportRepository reportRepo = reportRepository();
        RequestApprovalRepository approvalRepo = approvalRepository();
        RequestPartDecisionRepository decisionRepo = decisionRepository();
        PaymentIntentRepository intentRepo = intentRepository();
        PaymentIntentPartRepository itemRepo = itemRepository();
        RequestStatusHistoryRepository historyRepo = mock(RequestStatusHistoryRepository.class);
        when(historyRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        EmployeeRepository employeeRepo = mock(EmployeeRepository.class);
        when(employeeRepo.findPricingEmployeesForUpdate(eq(EmployeeRole.PRICING), any(), eq(UserStatus.ACTIVE)))
                .thenReturn(List.of(pricer));

        NotificationService notifications = mock(NotificationService.class);
        SocketService sockets = mock(SocketService.class);
        RequestMapper requestMapper = mock(RequestMapper.class);
        PricingRequestMapper pricingMapper = mock(PricingRequestMapper.class);

        RepairCycleService cycleService = new RepairCycleService(
                partRepo, changeRepo, cycleRepo, reportRepo, approvalRepo, itemRepo, intentRepo);
        PartPaymentService partPaymentService = new PartPaymentService(reportRepo, partRepo, approvalRepo,
                decisionRepo, itemRepo, intentRepo, cycleService);
        this.notifications = notifications;
        flow = new RepairFlowService(requestRepo, reportRepo, cycleRepo, flowStore.purchaseRepo(),
                flowStore.repairRepo(), flowStore.inspectionRepo(), flowStore.invoiceRepo(), historyRepo,
                partPaymentService, cycleService, new InvoiceFileStorage(invoiceDir.toString()),
                new InvoiceAccessPolicy(""), notifications);
        partsService = new PartsService(partRepo, requestRepo, requestMapper, pricingMapper,
                sockets, mock(RequestNoteRepository.class), cycleService, historyRepo, flow);
        assignmentService = new PricingAssignmentService(employeeRepo, requestRepo, historyRepo,
                sockets, notifications, mock(RequestQueryService.class), requestMapper,
                partsService, cycleService, cycleRepo, flowStore.inspectionRepo());
        ReflectionTestUtils.setField(assignmentService, "baseCapacity", 10);
        ReflectionTestUtils.setField(assignmentService, "capacityIncrement", 5);
        ReflectionTestUtils.setField(assignmentService, "busyThreshold", 8);
        pricingService = new RequestPricingService(requestRepo, partRepo, historyRepo,
                notifications, reportRepo, mock(RequestNoteRepository.class), approvalRepo,
                sockets, mock(CarServiceRequestService.class), pricingMapper, requestMapper,
                cycleService, cycleRepo);
        reportService = new RepairReportService(requestRepo, reportRepo, partRepo, approvalRepo,
                cycleRepo, cycleService, partsService, notifications, sockets, requestMapper);

        approvalService = new PartApprovalService(requestRepo, reportRepo, partRepo, approvalRepo,
                decisionRepo, itemRepo, intentRepo, cycleService, partPaymentService, partsService,
                notifications, sockets, requestMapper);

        authService = mock(AuthService.class);
        http = mock(HttpServletRequest.class);
        otherHttp = mock(HttpServletRequest.class);
        when(authService.getAuthenticatedUser(http)).thenReturn(customer.getUser());
        when(authService.getAuthenticatedUser(otherHttp)).thenReturn(otherCustomer.getUser());
        walletService = mock(WalletService.class);
        coupons = mock(CouponService.class);
        AppointmentService appointmentService = mock(AppointmentService.class);
        CarServiceRequestService carService = mock(CarServiceRequestService.class);
        when(carService.toResponseDto(any())).thenAnswer(i -> {
            org.example.tears.OutDTO.RequestResponseDto dto = new org.example.tears.OutDTO.RequestResponseDto();
            dto.setId(((CarServiceRequest) i.getArgument(0)).getId());
            dto.setStatus("OK");
            return dto;
        });
        paymentService = new PaymentIntentService(intentRepo, requestRepo, carService,
                notifications, approvalRepo, reportRepo, requestMapper, authService, walletService, sockets,
                appointmentService, coupons, partPaymentService, mock(RealtimeEventService.class));
        moyasar = mock(RestTemplate.class);
        ReflectionTestUtils.setField(paymentService, "restTemplate", moyasar);
        ReflectionTestUtils.setField(paymentService, "secretKey", "sk_test");
        ReflectionTestUtils.setField(paymentService, "callbackUrl", "https://cb");
        ReflectionTestUtils.setField(paymentService, "successUrl", "https://ok");
        ReflectionTestUtils.setField(paymentService, "backUrl", "https://back");
        ReflectionTestUtils.setField(paymentService, "webhookToken", "hook-token");
    }

    // =====================================================================
    // 1-4: القرارات
    // =====================================================================

    @Test
    void t01_approveOnePartAndRejectAnother() {
        RequestReport report = sentReportWithTwoParts();

        decide(report, a(report), PartDecision.APPROVED);
        PartApprovalReportDto view = decide(report, b(report), PartDecision.REJECTED);

        assertEquals(ReportDecisionStatus.MIXED, view.getSummary().getDecisionStatus());
        assertEquals(1, view.getSummary().getApprovedCount());
        assertEquals(1, view.getSummary().getRejectedCount());
        assertEquals(0, view.getSummary().getPendingCount());
        // المستحق: A فقط = 350 + 15%
        assertEquals(350.0, view.getSummary().getDueSubtotal());
        assertEquals(402.5, view.getSummary().getAmountDue());
        // الموافقة على قطعة لا تعني اعتماد التقرير كاملًا ولا تغيّر حالة الطلب
        assertNull(approvalOf(report).getApproved());
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.WAITING_APPROVAL, request.getCustomerStatus());
        // القرار محفوظ مع الوقت والعميل والإصدار والقطعة
        RequestPartDecision row = decisionOf(report, a(report));
        assertSame(customer, row.getCustomer());
        assertSame(report, row.getReport());
        assertNotNull(row.getDecidedAt());
        assertEquals(sourceOf(a(report)), row.getSourcePartId());
        assertSame(report.getPricingCycle(), row.getPricingCycle());
    }

    @Test
    void t02_approveAllParts() {
        RequestReport report = sentReportWithTwoParts();

        PartApprovalReportDto view = decideAll(report,
                input(a(report), PartDecision.APPROVED), input(b(report), PartDecision.APPROVED));

        assertEquals(ReportDecisionStatus.ALL_APPROVED, view.getSummary().getDecisionStatus());
        assertEquals(450.0, view.getSummary().getDueSubtotal());
        assertEquals(517.5, view.getSummary().getAmountDue());
        assertNull(approvalOf(report).getApproved(), "يبقى غير مكتمل حتى السداد");
        assertFalse(view.getSummary().getReadyForRepair());
    }

    @Test
    void t03_rejectAllPartsKeepsRequestOpen() {
        RequestReport report = sentReportWithTwoParts();

        PartApprovalReportDto view = decideAll(report,
                input(a(report), PartDecision.REJECTED), input(b(report), PartDecision.REJECTED));

        assertEquals(ReportDecisionStatus.ALL_REJECTED, view.getSummary().getDecisionStatus());
        assertEquals(0.0, view.getSummary().getAmountDue());
        assertEquals(Boolean.FALSE, approvalOf(report).getApproved());
        // الرفض لا ينهي الطلب ولا ينقله للتسليم
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.WAITING_APPROVAL, request.getCustomerStatus());
        assertFalse(Boolean.TRUE.equals(request.getCustomerSelectedDelivery()));
    }

    @Test
    void t04_somePartsUndecided() {
        RequestReport report = sentReportWithTwoParts();

        PartApprovalReportDto view = decide(report, a(report), PartDecision.APPROVED);

        assertEquals(ReportDecisionStatus.PARTIALLY_DECIDED, view.getSummary().getDecisionStatus());
        assertEquals(1, view.getSummary().getPendingCount());
        PartApprovalItemDto undecided = item(view, b(report));
        assertNull(undecided.getDecision());
        assertTrue(undecided.getDecisionRequired());
        // يمكن دفع المعتمد فقط، والقطعة غير المقرَّرة لا تدخل
        PartPaymentPreviewDto preview = paymentService.previewPartPayment(REQUEST_ID, null, http);
        assertEquals(List.of(a(report).getId()), preview.getParts().stream().map(PartApprovalItemDto::getPartId).toList());
        // لا جاهزية للإصلاح حتى تُقرَّر كل القطع
        payWithWallet();
        assertFalse(approvalService.getSummary(REQUEST_ID, customer).getReadyForRepair());
    }

    // =====================================================================
    // 5-7: ما يُدفع وكم
    // =====================================================================

    @Test
    void t05_rejectedPartsAreNeverCharged() {
        RequestReport report = sentReportWithTwoParts();
        decideAll(report, input(a(report), PartDecision.REJECTED), input(b(report), PartDecision.REJECTED));

        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, http));
        assertThrows(ApiException.class, () -> paymentService.prepareFinalMobilePayment(REQUEST_ID, http));
        assertThrows(ApiException.class, () -> paymentService.createFinalCheckout(REQUEST_ID, http));
        assertTrue(intents.isEmpty());
        verifyNoInteractions(walletService);

        decide(report, a(report), PartDecision.APPROVED);
        paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        assertEquals(List.of(sourceOf(a(report))), itemsOf(intents.get(0)).stream()
                .map(PaymentIntentPart::getSourcePartId).toList());
    }

    @Test
    void t06_undecidedPartsCannotBePaid() {
        sentReportWithTwoParts();

        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, http));
        assertThrows(ApiException.class, () -> paymentService.previewPartPayment(REQUEST_ID, null, http));
        assertThrows(ApiException.class, () -> paymentService.prepareFinalMobilePayment(REQUEST_ID, http));
        assertTrue(intents.isEmpty());
        assertTrue(items.isEmpty());
    }

    @Test
    void t07_amountCoversApprovedPartsOnlyAndIgnoresFrontendPrices() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);
        decide(report, b(report), PartDecision.REJECTED);

        PartPaymentPreviewDto preview = paymentService.previewPartPayment(REQUEST_ID, null, http);
        assertEquals(350.0, preview.getSubtotal());
        assertEquals(0.0, preview.getDiscount());
        assertEquals(52.5, preview.getVat());
        assertEquals(402.5, preview.getTotal());
        assertEquals(40_250, preview.getPayableHalalah());

        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        assertEquals(40_250, prepared.getAmount());
        PaymentIntent intent = intents.get(0);
        assertSame(report, intent.getReport());
        assertEquals(1, itemsOf(intent).size());
        PaymentIntentPart line = itemsOf(intent).get(0);
        assertEquals(350.0, line.getLineAmount());
        assertSame(a(report), line.getPart());
        assertSame(report.getPricingCycle(), line.getPricingCycle());
        assertNotNull(line.getDecision());
    }

    @Test
    void t07b_requestCouponDiscountIsAppliedOnceAcrossSeveralPayments() {
        Coupon coupon = new Coupon();
        coupon.setFixedDiscount(50);
        request.setCoupon(coupon);
        RequestReport report = sentReportWithTwoParts();

        decide(report, a(report), PartDecision.APPROVED);
        payWithWallet();
        PaymentIntent first = intents.get(0);
        assertEquals(RepairCycleService.round((350 - 50) * 1.15), first.getInitialPaymentAmount());

        decide(report, b(report), PartDecision.APPROVED);
        PartPaymentPreviewDto second = paymentService.previewPartPayment(REQUEST_ID, null, http);
        assertEquals(0.0, second.getDiscount(), "الخصم الثابت لا يتكرر في الدفعة الثانية");
        assertEquals(115.0, second.getTotal());
    }

    // =====================================================================
    // 8-10: نجاح/فشل/تكرار الدفع
    // =====================================================================

    @Test
    void t08_successfulPaymentUpdatesPartAndReportStatuses() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);
        decide(report, b(report), PartDecision.REJECTED);

        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        // قبل تأكيد المزود: القطعة قيد الدفع وليست مدفوعة
        assertEquals(PartPaymentStatus.PAYMENT_IN_PROGRESS,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        assertFalse(request.isFinalPaid());

        moyasarPayment("pay_1", "paid", prepared.getAmount(), prepared.getGivenId());
        paymentService.confirmFinalMobilePayment(confirm(prepared.getPaymentAttemptId(), "pay_1"), http);

        PartApprovalReportDto view = approvalService.getCurrentReport(REQUEST_ID, customer);
        assertEquals(PartPaymentStatus.PAID, item(view, a(report)).getPaymentStatus());
        assertEquals(PartDecision.APPROVED, item(view, a(report)).getDecision());
        assertTrue(item(view, a(report)).getReadyForRepair());
        assertEquals(PartPaymentStatus.UNPAID, item(view, b(report)).getPaymentStatus());
        assertFalse(item(view, b(report)).getReadyForRepair());
        assertTrue(view.getSummary().getReadyForRepair());
        assertEquals(402.5, view.getSummary().getPaidTotal());
        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertEquals("pay_1", intents.get(0).getPaymentId());
        assertEquals(Boolean.TRUE, approvalOf(report).getApproved());
        assertTrue(request.isFinalPaid());
        assertEquals(PaymentItemStatus.PAID, items.get(0).getStatus());
        assertEquals(sourceOf(a(report)), items.get(0).getSettledPartId());
        assertTrue(partChanges.stream().anyMatch(c -> c.getAction() == PartChangeAction.PAID));
        // الإصلاح لم يبدأ تلقائيًا
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
    }

    @Test
    void t09_failedPaymentLeavesPartsUnpaid() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);

        // المحفظة: فشل الخصم لا يُنشئ أي سجل
        doThrow(new ApiException("رصيد المحفظة غير كافي"))
                .when(walletService).payFromWallet(any(), anyInt(), anyString());
        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, http));
        assertTrue(intents.isEmpty());

        // البطاقة: Moyasar يرد failed → المحاولة FAILED والقطعة غير مدفوعة
        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        moyasarPayment("pay_x", "failed", prepared.getAmount(), prepared.getGivenId());
        assertThrows(ApiException.class, () -> paymentService.confirmFinalMobilePayment(
                confirm(prepared.getPaymentAttemptId(), "pay_x"), http));

        assertEquals(PaymentStatus.FAILED, intents.get(0).getPaymentStatus());
        assertEquals(PaymentItemStatus.FAILED, items.get(0).getStatus());
        assertNull(items.get(0).getSettledPartId());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        assertFalse(request.isFinalPaid());
        assertNull(approvalOf(report).getApproved());
        // يمكن المحاولة مجددًا بمحاولة جديدة، ويمكن تغيير القرار بعد الفشل
        paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        assertEquals(2, intents.size());
    }

    @Test
    void t10_samePartCannotBePaidTwice() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);

        // إعادة الطلب أثناء محاولة قائمة تعيد نفس المحاولة (لا محاولات مكررة)
        FinalMobilePaymentResponse first = paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        FinalMobilePaymentResponse again = paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        assertEquals(first.getPaymentAttemptId(), again.getPaymentAttemptId());
        assertEquals(1, intents.size());
        // ولا يمكن فتح فاتورة أو دفع بالمحفظة لنفس القطع بالتوازي
        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, http));
        // ولا تغيير للقرار أثناء الدفع
        assertThrows(ApiException.class, () -> decide(report, a(report), PartDecision.REJECTED));

        // انتهت صلاحية المحاولة الأولى → محاولة ثانية تُدفع
        intents.get(0).setExpiresAt(TimeUtil.now().minusMinutes(1));
        FinalMobilePaymentResponse second = paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        assertNotEquals(first.getPaymentAttemptId(), second.getPaymentAttemptId());
        assertEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());
        moyasarPayment("pay_2", "paid", second.getAmount(), second.getGivenId());
        paymentService.confirmFinalMobilePayment(confirm(second.getPaymentAttemptId(), "pay_2"), http);

        // سداد متأخر للمحاولة الأولى (المنتهية) يصل من Moyasar: يُرفض ولا يُحتسب، ويُعلَّم للمراجعة/الاسترداد
        moyasarPayment("pay_1", "paid", first.getAmount(), first.getGivenId());
        ApiException expired = assertThrows(ApiException.class, () ->
                paymentService.confirmFinalMobilePayment(confirm(first.getPaymentAttemptId(), "pay_1"), http));
        assertEquals("انتهت صلاحية عملية الدفع، يرجى إنشاء عملية دفع جديدة", expired.getMessage());

        long settled = items.stream().filter(i -> sourceOf(a(report)).equals(i.getSettledPartId())).count();
        assertEquals(1, settled);
        PaymentIntentPart late = itemsOf(intents.get(0)).get(0);
        assertEquals(PaymentItemStatus.EXPIRED, late.getStatus());
        assertEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_1", intents.get(0).getPricingMessage());
        // لا شيء متبقٍ للدفع، ولا يمكن تغيير قرار القطعة المدفوعة
        assertThrows(ApiException.class, () -> paymentService.prepareFinalMobilePayment(REQUEST_ID, http));
        assertThrows(ApiException.class, () -> decide(report, a(report), PartDecision.REJECTED));
    }

    // =====================================================================
    // 11: حماية القطع المدفوعة
    // =====================================================================

    @Test
    void t11_paidPartCannotBeEditedDeletedOrRepriced() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);
        decide(report, b(report), PartDecision.REJECTED);
        payWithWallet();

        RequestPart paidWorking = working("Brake pads");
        RequestPart unpaidWorking = working("Oil filter");

        assertThrows(ApiException.class, () -> partsService.updatePart(
                REQUEST_ID, paidWorking.getId(), part("Brake pads", 9, 50), technician));
        assertThrows(ApiException.class, () -> partsService.deletePart(REQUEST_ID, paidWorking.getId(), technician));
        assertEquals(2, paidWorking.getQuantity());
        assertEquals(150, paidWorking.getFinalPrice());

        // القطعة المرفوضة غير المدفوعة يمكن تعديلها لإعادة عرضها
        PartDto edit = part("Oil filter", 1, 20);
        edit.setFinalPrice(60);
        partsService.updatePart(REQUEST_ID, unpaidWorking.getId(), edit, technician);
        assertEquals(60, unpaidWorking.getFinalPrice());

        // التسعير في دورة جديدة لا يغيّر سعر المدفوعة
        PartsDetailsDto view = partsService.getParts(REQUEST_ID, technician);
        PartReportDto paidRow = view.getParts().stream()
                .filter(p -> p.getPartId().equals(paidWorking.getId())).findFirst().orElseThrow();
        assertTrue(paidRow.getPaid());
        assertTrue(paidRow.getLocked());

        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        addParts(part("Spark plug", 4, 40));
        sendToPricing();
        pricingService.startPricing(REQUEST_ID, pricer);
        assertThrows(ApiException.class, () -> price(paidWorking, 999));
        assertEquals(150, paidWorking.getFinalPrice());

        // موظف الصيانة يرى القطع المعتمدة المدفوعة
        List<TechnicianPartStatusDto> statuses = approvalService.getTechnicianPartStatuses(REQUEST_ID, technician);
        TechnicianPartStatusDto paidStatus = statuses.stream()
                .filter(s -> s.getPartId().equals(paidWorking.getId())).findFirst().orElseThrow();
        assertEquals(PartPaymentStatus.PAID, paidStatus.getPaymentStatus());
        assertTrue(paidStatus.getReadyForRepair());
        assertTrue(paidStatus.getLocked());
        TechnicianPartStatusDto rejected = statuses.stream()
                .filter(s -> s.getPartId().equals(unpaidWorking.getId())).findFirst().orElseThrow();
        assertEquals(PartDecision.REJECTED, rejected.getDecision());
        assertFalse(rejected.getReadyForRepair());
    }

    // =====================================================================
    // 12-13: الإصدارات والقطع الإضافية
    // =====================================================================

    @Test
    void t12_newReportVersionKeepsPreviousDecisionsAndPayments() {
        RequestReport v1 = sentReportWithTwoParts();
        decide(v1, a(v1), PartDecision.APPROVED);
        decide(v1, b(v1), PartDecision.REJECTED);
        payWithWallet();

        // الفني يعيد عرض القطعة المرفوضة بسعر جديد في إصدار جديد
        PartDto edit = part("Oil filter", 1, 20);
        edit.setFinalPrice(60);
        partsService.updatePart(REQUEST_ID, working("Oil filter").getId(), edit, technician);
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);
        RequestReport v2 = reports.get(1);

        // الإصدار الأول وقراراته ومدفوعاته محفوظة كما هي
        assertEquals(2, reports.size());
        assertFalse(v1.getLatest());
        assertEquals(PartDecision.APPROVED, decisionOf(v1, a(v1)).getDecision());
        assertEquals(PartDecision.REJECTED, decisionOf(v1, b(v1)).getDecision());
        assertSame(v1, intents.get(0).getReport());

        PartApprovalReportDto view = approvalService.getCurrentReport(REQUEST_ID, customer);
        assertEquals(v2.getId(), view.getReportId());
        PartApprovalItemDto paidInV2 = item(view, a(v2));
        assertEquals(PartPaymentStatus.PAID, paidInV2.getPaymentStatus());
        assertEquals(PartDecision.APPROVED, paidInV2.getDecision());
        assertTrue(paidInV2.getDecisionCarriedFromPayment());
        assertFalse(paidInV2.getDecisionRequired());
        assertFalse(paidInV2.getCanChangeDecision());
        // القطعة المعروضة مجددًا تحتاج قرارًا جديدًا
        assertTrue(item(view, b(v2)).getDecisionRequired());
        assertEquals(1, view.getSummary().getPendingCount());

        // السجل يعرض الإصدارين
        CustomerApprovalHistoryDto history = approvalService.getHistory(REQUEST_ID, customer);
        assertEquals(2, history.getReports().size());
        assertEquals(1, history.getPayments().size());
        assertEquals(v1.getId(), history.getPayments().get(0).getReportId());
        assertTrue(history.getDecisionLog().stream().anyMatch(d -> d.getAction() == PartChangeAction.PAID));
    }

    @Test
    void t13_additionalPartsAreChargedWithoutRechargingPaidParts() {
        RequestReport v1 = sentReportWithTwoParts();
        decide(v1, a(v1), PartDecision.APPROVED);
        decide(v1, b(v1), PartDecision.REJECTED);
        payWithWallet();
        partsService.deletePart(REQUEST_ID, working("Oil filter").getId(), technician);

        // أثناء الإصلاح: قطعة إضافية → دورة تسعير جديدة مستقلة
        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        addParts(part("Spark plug", 4, 40));
        assertEquals(StaffRequestStatus.PARTS_REGISTERING, request.getStaffStatus());
        sendToPricing();
        pricingService.startPricing(REQUEST_ID, pricer);
        price(working("Spark plug"), 25);
        pricingService.finishPricing(REQUEST_ID, pricer);
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);
        RequestReport v2 = reports.get(1);
        assertEquals(2, v2.getPricingCycle().getCycleNumber());

        RequestPart spark = snapshot(v2, "Spark plug");
        PartApprovalReportDto view = approvalService.getCurrentReport(REQUEST_ID, customer);
        assertFalse(item(view, snapshot(v2, "Brake pads")).getDecisionRequired());
        assertTrue(item(view, spark).getDecisionRequired());

        decide(v2, spark, PartDecision.APPROVED);
        PartPaymentPreviewDto preview = paymentService.previewPartPayment(REQUEST_ID, null, http);
        // 4 × 25 + 40 = 140 فقط، دون القطعة المدفوعة في الدورة الأولى
        assertEquals(140.0, preview.getSubtotal());
        assertEquals(161.0, preview.getTotal());
        payWithWallet();

        PaymentIntent second = intents.get(1);
        assertSame(v2, second.getReport());
        assertEquals(List.of(sourceOf(spark)),
                itemsOf(second).stream().map(PaymentIntentPart::getSourcePartId).toList());
        assertSame(cycles.get(1), itemsOf(second).get(0).getPricingCycle());
        assertEquals(161.0, second.getInitialPaymentAmount());
        verify(walletService).payFromWallet(any(), eq(40_250), anyString());
        verify(walletService).payFromWallet(any(), eq(16_100), anyString());
        assertEquals(2, items.stream().filter(i -> i.getStatus() == PaymentItemStatus.PAID).count());
    }

    @Test
    void t13b_legacyFullReportPaymentIsBackfilledBeforeAdditionalParts() {
        // طلب قديم: تقرير بلا دورة، اعتُمد ودُفع كاملًا بمحاولة FINAL_PAYMENT بلا عناصر قطع
        addParts(part("Brake pads", 2, 50));
        RequestPart workingA = working("Brake pads");
        workingA.setFinalPrice(150);
        workingA.setPriced(true);
        RequestReport legacy = new RequestReport();
        legacy.setRequest(request);
        legacy.setVersion(1);
        legacy.setLatest(true);
        legacy.setCreatedAt(LocalDateTime.now().minusDays(1));
        reports.add(legacy);
        legacy.setId(ids.incrementAndGet());
        RequestApproval approval = new RequestApproval();
        approval.setId(ids.incrementAndGet());
        approval.setReport(legacy);
        approval.setRequest(request);
        approval.setApproved(true);
        approvals.add(approval);
        PaymentIntent legacyPaid = new PaymentIntent();
        legacyPaid.setId(ids.incrementAndGet());
        legacyPaid.setType(PaymentIntentType.FINAL_PAYMENT);
        legacyPaid.setReport(legacy);
        legacyPaid.setCustomer(customer);
        legacyPaid.setPaymentStatus(PaymentStatus.PAID);
        legacyPaid.setInitialPaymentAmount(402.5);
        legacyPaid.setCreatedAt(LocalDateTime.now().minusDays(1));
        intents.add(legacyPaid);
        request.setFinalPaid(true);
        request.setStaffStatus(StaffRequestStatus.REPAIRING);

        addParts(part("Spark plug", 4, 40));

        assertTrue(items.stream().anyMatch(i -> i.getSettledPartId().equals(workingA.getId())
                && i.getPaymentIntent() == legacyPaid));
        assertThrows(ApiException.class, () -> partsService.updatePart(
                REQUEST_ID, workingA.getId(), part("Brake pads", 3, 50), technician));
    }

    @Test
    void t13c_legacyFinalPaidWithoutApprovedReportOrItemsIsBlocked() {
        // مدفوع نهائيًا بالمسار القديم بلا تقرير معتمد وبلا سجلات دفع للقطع (مثل الطلب 9):
        // لا نعرف ما دُفع، فلا تُضاف قطع جديدة حتى المراجعة بدل احتسابها غير مدفوعة
        addParts(part("Brake pads", 2, 50));
        RequestReport legacy = new RequestReport();
        legacy.setRequest(request);
        legacy.setVersion(1);
        legacy.setLatest(true);
        legacy.setCreatedAt(LocalDateTime.now().minusDays(1));
        reports.add(legacy);
        legacy.setId(ids.incrementAndGet());
        request.setFinalPaid(true);
        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        int partsBefore = parts.size();

        assertThrows(ApiException.class, () -> addParts(part("Spark plug", 4, 40)));
        assertTrue(items.isEmpty());
        assertEquals(partsBefore, parts.size());
    }

    @Test
    void t13d_legacyWalletSettlementWithoutIntentAppearsInHistoryAndLocksPart() {
        // سجل مُرحَّل بـ 04d: دليل السداد حركة محفظة بلا محاولة دفع (payment_intent_id = NULL)
        addParts(part("Brake pads", 2, 100));
        RequestPart workingA = working("Brake pads");
        workingA.setFinalPrice(100);
        workingA.setLaborCost(200);
        workingA.setPriced(true);
        RequestReport paidReport = new RequestReport();
        paidReport.setRequest(request);
        paidReport.setVersion(1);
        paidReport.setLatest(true);
        paidReport.setCreatedAt(LocalDateTime.now().minusDays(1));
        reports.add(paidReport);
        paidReport.setId(ids.incrementAndGet());
        WalletTransaction tx = new WalletTransaction();
        tx.setId(51);
        tx.setAmount(46_000);
        tx.setType(TransactionType.PAYMENT);
        tx.setCreatedAt(LocalDateTime.now().minusDays(1));
        PaymentIntentPart item = new PaymentIntentPart();
        item.setId(ids.incrementAndGet());
        item.setRequest(request);
        item.setReport(paidReport);
        item.setPart(workingA);
        item.setSourcePartId(workingA.getId());
        item.setSettledPartId(workingA.getId());
        item.setLineAmount(400.0);
        item.setStatus(PaymentItemStatus.PAID);
        item.setLegacySource(LegacyPaymentSource.LEGACY_WALLET);
        item.setWalletTransaction(tx);
        item.setCreatedAt(LocalDateTime.now());
        item.setSettledAt(tx.getCreatedAt());
        items.add(item);
        request.setFinalPaid(true);

        List<PartPaymentHistoryDto> history = approvalService.paymentHistory(REQUEST_ID);
        assertEquals(1, history.size());
        PartPaymentHistoryDto row = history.get(0);
        assertNull(row.getPaymentIntentId());
        assertEquals(PaymentMethod.WALLET, row.getMethod());
        assertEquals(PaymentStatus.PAID, row.getStatus());
        assertEquals(460.0, row.getAmount());
        assertEquals(paidReport.getId(), row.getReportId());
        assertEquals(List.of(workingA.getId()), row.getParts().stream()
                .map(PartPaymentHistoryDto.Item::getSourcePartId).toList());

        request.setStaffStatus(StaffRequestStatus.PARTS_REGISTERING);
        assertThrows(ApiException.class, () -> partsService.updatePart(
                REQUEST_ID, workingA.getId(), part("Brake pads", 3, 100), technician));
    }

    @Test
    void t13e_legacyFinalPaidWithoutEvidenceBlocksCustomerDecisionsAndPayment() {
        // مثل الطلب 9: final_paid بلا سجلات دفع للقطع وبلا محاولة دفع مدفوعة للتقرير الحالي
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);
        request.setFinalPaid(true);

        assertThrows(ApiException.class, () -> decide(report, b(report), PartDecision.APPROVED));
        assertThrows(ApiException.class, () -> paymentService.previewPartPayment(REQUEST_ID, null, http));
        assertThrows(ApiException.class, this::payWithWallet);
        assertTrue(intents.isEmpty());
        assertTrue(items.isEmpty());
        verify(walletService, never()).payFromWallet(any(), anyInt(), anyString());
    }

    // =====================================================================
    // 14-15: الصلاحيات والتقارير غير المرسلة
    // =====================================================================

    @Test
    void t14_customerCannotAccessAnotherCustomersReport() {
        RequestReport report = sentReportWithTwoParts();

        assertThrows(ApiException.class, () -> approvalService.getCurrentReport(REQUEST_ID, otherCustomer));
        assertThrows(ApiException.class, () -> approvalService.getReport(report.getId(), otherCustomer));
        assertThrows(ApiException.class, () -> approvalService.getSummary(REQUEST_ID, otherCustomer));
        assertThrows(ApiException.class, () -> approvalService.getHistory(REQUEST_ID, otherCustomer));
        assertThrows(ApiException.class, () -> approvalService.decide(REQUEST_ID, report.getId(),
                a(report).getId(), input(a(report), PartDecision.APPROVED), otherCustomer));
        // جزء من تقرير طلب آخر لا يُقبل عبر طلب العميل نفسه
        assertThrows(ApiException.class, () -> approvalService.decide(OTHER_REQUEST_ID, report.getId(),
                a(report).getId(), input(a(report), PartDecision.APPROVED), otherCustomer));
        decide(report, a(report), PartDecision.APPROVED);
        assertThrows(ApiException.class, () -> paymentService.previewPartPayment(REQUEST_ID, null, otherHttp));
        assertThrows(ApiException.class, () -> paymentService.prepareFinalMobilePayment(REQUEST_ID, otherHttp));
        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, otherHttp));
        assertTrue(decisions.stream().allMatch(d -> d.getCustomer() == customer));
        assertTrue(intents.isEmpty());
    }

    @Test
    void t15_noDecisionOnUnsentReport() {
        pricedAndBackToTechnician();
        reportService.createReport(REQUEST_ID, technician);
        RequestReport draft = reports.get(0);

        assertThrows(ApiException.class, () -> decide(draft, a(draft), PartDecision.APPROVED));
        assertThrows(ApiException.class, () -> approvalService.getReport(draft.getId(), customer));
        assertTrue(decisions.isEmpty());

        // بعد الإرسال ثم إنشاء إصدار جديد غير مرسل: الإصدار السابق لم يعد يقبل القرارات
        reportService.sendLatestReport(REQUEST_ID, technician);
        PartDto edit = part("Brake pads", 2, 50);
        edit.setFinalPrice(140);
        partsService.updatePart(REQUEST_ID, working("Brake pads").getId(), edit, technician);
        assertThrows(ApiException.class, () -> decide(draft, a(draft), PartDecision.APPROVED),
                "تعديل القطع بعد الإرسال يوقف القرارات حتى الإصدار الجديد");
        reportService.createReport(REQUEST_ID, technician);
        assertThrows(ApiException.class, () -> decide(draft, a(draft), PartDecision.APPROVED));
        RequestReport unsentV2 = reports.get(1);
        assertThrows(ApiException.class, () -> decide(unsentV2, a(unsentV2), PartDecision.APPROVED));
        assertTrue(decisions.isEmpty());
    }

    // =====================================================================
    // 16: callbacks و webhook والإشعارات المكررة
    // =====================================================================

    @Test
    void t16_invoiceCallbackWebhookAndDuplicateNotifications() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);
        decide(report, b(report), PartDecision.REJECTED);

        // فاتورة Moyasar
        when(moyasar.postForEntity(eq("https://api.moyasar.com/v1/invoices"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", "inv_1", "url", "https://pay/inv_1")));
        CheckoutResponse checkout = paymentService.createFinalCheckout(REQUEST_ID, http);
        assertEquals(40_250, checkout.getAmount());
        // إعادة الطلب تعيد نفس الفاتورة
        assertEquals(checkout.getPaymentIntentId(),
                paymentService.createFinalCheckout(REQUEST_ID, http).getPaymentIntentId());
        verify(moyasar, times(1)).postForEntity(anyString(), any(HttpEntity.class), eq(Map.class));

        // إشعار "failed" غير موثوق والفاتورة ما زالت قائمة لدى المزود: لا تغيير
        moyasarInvoice("inv_1", "initiated", 40_250, null);
        paymentService.handleFinalInvoiceCallback(Map.of("id", "inv_1", "status", "failed"));
        assertEquals(PaymentStatus.INITIATED, intents.get(0).getPaymentStatus());

        // الدفع الناجح
        moyasarInvoice("inv_1", "paid", 40_250, "pay_inv");
        paymentService.handleFinalInvoiceCallback(Map.of("id", "inv_1", "status", "paid"));
        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertEquals("pay_inv", intents.get(0).getPaymentId());
        long paidChanges = partChanges.stream().filter(c -> c.getAction() == PartChangeAction.PAID).count();

        // نفس الإشعار مرة ثانية وثالثة: لا معالجة مكررة
        paymentService.handleFinalInvoiceCallback(Map.of("id", "inv_1", "status", "paid"));
        paymentService.handleFinalInvoiceCallback(Map.of("id", "inv_1", "status", "paid"));
        assertEquals(paidChanges, partChanges.stream().filter(c -> c.getAction() == PartChangeAction.PAID).count());
        assertEquals(1, items.stream().filter(i -> i.getSettledPartId() != null).count());

        // webhook لدفعة داخل التطبيق (قطعة أخرى بعد تغيير القرار)، ثم تكراره
        decide(report, b(report), PartDecision.APPROVED);
        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, http);
        assertEquals(11_500, prepared.getAmount());
        moyasarPayment("pay_hook", "paid", prepared.getAmount(), prepared.getGivenId());
        String body = "{\"id\":\"pay_hook\",\"status\":\"paid\",\"amount\":" + prepared.getAmount()
                + ",\"currency\":\"SAR\",\"metadata\":{\"givenId\":\"" + prepared.getGivenId() + "\"}}";
        assertThrows(ApiException.class, () -> paymentService.handleWebhook("wrong-token", body));
        paymentService.handleWebhook("hook-token", body);
        paymentService.handleWebhook("hook-token", body);

        PaymentIntent mobile = intents.get(1);
        assertEquals(PaymentStatus.PAID, mobile.getPaymentStatus());
        assertEquals(2, items.stream().filter(i -> i.getStatus() == PaymentItemStatus.PAID).count());
        assertTrue(approvalService.getSummary(REQUEST_ID, customer).getReadyForRepair());
        assertEquals(Boolean.TRUE, approvalOf(report).getApproved());

        // فشل فاتورة مؤكَّد من المزود يعلّم المحاولة FAILED
        PaymentIntent failing = new PaymentIntent();
        failing.setId(ids.incrementAndGet());
        failing.setType(PaymentIntentType.FINAL_PAYMENT);
        failing.setReport(report);
        failing.setCustomer(customer);
        failing.setInvoiceId("inv_f");
        failing.setPaymentStatus(PaymentStatus.INITIATED);
        failing.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        failing.setInitialPaymentAmountHalalah(100);
        failing.setCreatedAt(LocalDateTime.now());
        intents.add(failing);
        moyasarInvoice("inv_f", "failed", 100, null);
        paymentService.handleFinalInvoiceCallback(Map.of("id", "inv_f", "status", "failed"));
        assertEquals(PaymentStatus.FAILED, failing.getPaymentStatus());
    }

    @Test
    void t17_legacyRejectEndpointRejectsRemainingPartsOnly() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);

        approvalService.rejectRemaining(REQUEST_ID, "السعر مرتفع", customer);

        assertEquals(PartDecision.APPROVED, decisionOf(report, a(report)).getDecision());
        assertEquals(PartDecision.REJECTED, decisionOf(report, b(report)).getDecision());
        assertEquals("السعر مرتفع", approvalOf(report).getCustomerNote());
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
    }

    @Test
    void t18_modificationRequestDecidesPartsAndLeadsToCustomerModificationVersion() {
        RequestReport v1 = sentReportWithTwoParts();
        CustomerPartDto keepA = new CustomerPartDto();
        keepA.setPartId(a(v1).getId());
        keepA.setQuantity(1); // كمية مختلفة → طلب تعديل للفني
        CustomerModifyReportDto dto = new CustomerModifyReportDto();
        dto.setParts(List.of(keepA)); // B غير مرسلة → رفض

        approvalService.requestModification(REQUEST_ID, dto, customer);

        assertNull(decisionOf(v1, a(v1)));
        assertEquals(PartDecision.REJECTED, decisionOf(v1, b(v1)).getDecision());
        assertNotNull(approvalOf(v1).getModificationRequestedAt());
        assertTrue(approvalOf(v1).getCustomerNote().contains("2 → 1"));
        // لا إنشاء إصدار ولا تغيير أسعار من جهة العميل
        assertEquals(1, reports.size());
        assertEquals(2, a(v1).getQuantity());

        partsService.updatePart(REQUEST_ID, working("Brake pads").getId(), part("Brake pads", 1, 25), technician);
        RepairReportDto v2 = reportService.createReport(REQUEST_ID, technician);
        assertEquals(ReportVersionType.CUSTOMER_MODIFICATION, v2.getVersionType());
    }

    // =====================================================================
    // 19-24: الشراء وفاتورة الشراء، دورة قطع جديدة أثناء الإصلاح، رفض التقرير، صلاحيات الفواتير
    // =====================================================================

    @Test
    void t19_partsGoToPurchasingOnlyAfterCustomerApprovalAndPayment() {
        RequestReport v1 = sentReportWithTwoParts();

        // لا قرار بعد
        assertThrows(ApiException.class, () -> flow.sendToPurchasing(REQUEST_ID, technician, null));
        decide(v1, a(v1), PartDecision.APPROVED);
        decide(v1, b(v1), PartDecision.REJECTED);
        // معتمدة لكن غير مدفوعة
        ApiException unpaid = assertThrows(ApiException.class,
                () -> flow.sendToPurchasing(REQUEST_ID, technician, null));
        assertTrue(unpaid.getMessage().contains("يسدد"));
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());
        assertTrue(flowStore.purchaseTasks.isEmpty());

        payWithWallet();
        // موظف التسعير لا يرسل للشراء
        assertThrows(ApiException.class, () -> flow.sendToPurchasing(REQUEST_ID, pricer, null));

        PurchaseTaskDto task = flow.sendToPurchasing(REQUEST_ID, technician, "اشترِ القطع المعتمدة");
        assertEquals(StaffRequestStatus.PURCHASING, request.getStaffStatus());
        assertEquals(PricingStatus.PURCHASING, request.getPricingStatus());
        assertEquals(CustomerRequestStatus.UNDER_REPAIR, request.getCustomerStatus());
        assertSame(pricer, request.getCurrentEmployee());
        assertEquals(v1.getId(), task.getReportId());
        // المرفوضة لا تدخل الشراء
        assertEquals(List.of("Brake pads"), task.getParts().stream().map(PurchasePartDto::getName).toList());
        verify(notifications).sendForRequest(eq(pricer.getUser()), eq(NotificationType.REQUEST_ASSIGNED), any(), any(),
                eq("مهمة شراء قطع جديدة"), anyString(), eq("New parts purchase task"), anyString(), anyString());

        // لا إرسال مكرر، ولا تغيير لقرارات العميل بعد الإرسال للشراء
        assertThrows(ApiException.class, () -> flow.sendToPurchasing(REQUEST_ID, technician, null));
        assertEquals(1, flowStore.purchaseTasks.size());
        assertThrows(ApiException.class, () -> decide(v1, b(v1), PartDecision.APPROVED));
    }

    @Test
    void t20_purchaseCannotFinishWithoutInvoiceAndReturnsToTechnicianStillPurchasing() {
        RequestReport v1 = purchasing();

        ApiException noInvoice = assertThrows(ApiException.class, () -> flow.completePurchase(REQUEST_ID, pricer));
        assertEquals(RepairFlowService.PURCHASE_INVOICE_REQUIRED_MESSAGE, noInvoice.getMessage());
        // فقط موظف التسعير المسند يرفع فاتورة الشراء
        assertThrows(ApiException.class,
                () -> flow.uploadPurchaseInvoice(REQUEST_ID, pdf("x"), null, technician));
        Employee otherPricer = employee(21, EmployeeRole.PRICING);
        ApiException notMine = assertThrows(ApiException.class,
                () -> flow.uploadPurchaseInvoice(REQUEST_ID, pdf("x"), null, otherPricer));
        assertEquals(403, notMine.getStatus());

        InvoiceDto invoice = flow.uploadPurchaseInvoice(REQUEST_ID, pdf("supplier-1"), "فاتورة المورد", pricer);
        assertEquals(InvoiceType.PURCHASE, invoice.getType());
        assertEquals(v1.getId(), invoice.getReportId());
        assertTrue(invoice.getDownloadPath().endsWith("/download"));
        // نفس الملف لا يُرفق مرتين، وملف آخر مسموح (الفاتورة للتقرير كاملًا لا لكل قطعة)
        assertThrows(ApiException.class, () -> flow.uploadPurchaseInvoice(REQUEST_ID, pdf("supplier-1"), null, pricer));
        flow.uploadPurchaseInvoice(REQUEST_ID, pdf("supplier-2"), null, pricer);
        // الملف محفوظ خارج /uploads العام
        assertTrue(java.nio.file.Files.exists(invoiceDir.resolve(flowStore.invoices.get(0).getStorageKey())));

        PurchaseTaskDto done = flow.completePurchase(REQUEST_ID, pricer);
        assertTrue(done.isCompleted());
        assertEquals(2, done.getInvoiceCount());
        assertEquals(StaffRequestStatus.PURCHASING, request.getStaffStatus(), "تبقى «جاري شراء القطع» حتى يبدأ الإصلاح");
        assertEquals(PricingStatus.PRICED, request.getPricingStatus());
        assertSame(technician, request.getCurrentEmployee());
        verify(notifications).sendForRequest(eq(technician.getUser()), eq(NotificationType.REQUEST_STATUS_CHANGED), any(), any(),
                eq("اكتمل شراء القطع"), anyString(), eq("Parts purchase completed"), anyString(), anyString());

        assertThrows(ApiException.class, () -> flow.completePurchase(REQUEST_ID, pricer));
        assertThrows(ApiException.class, () -> flow.uploadPurchaseInvoice(REQUEST_ID, pdf("late"), null, pricer));
        assertSame(flowStore.purchaseTasks.get(0), flow.assertPurchaseCompleted(REQUEST_ID));
    }

    @Test
    void t21_additionalPartsDuringRepairStartANewCycleWithoutTouchingThePreviousOne() {
        RequestReport v1 = purchasing();
        flow.uploadPurchaseInvoice(REQUEST_ID, pdf("supplier-1"), null, pricer);
        flow.completePurchase(REQUEST_ID, pricer);
        // PURCHASING → REPAIRING (كما ينفذه RequestWorkflowService)
        flow.assertPurchaseCompleted(REQUEST_ID);
        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        RepairCycle repair1 = flow.startRepairCycle(request, technician);
        flow.uploadRepairInvoice(REQUEST_ID, pdf("repair-1"), null, technician);

        RequestPart brakeSnapshot = a(v1);
        int brakeQty = brakeSnapshot.getQuantity();
        int brakePrice = brakeSnapshot.getFinalPrice();
        long paidItems = items.stream().filter(i -> i.getStatus() == PaymentItemStatus.PAID).count();

        // قطعة إضافية أثناء الإصلاح → «جاري تسجيل القطع» ودورة جديدة
        addParts(part("Spark plug", 4, 40));
        assertEquals(StaffRequestStatus.PARTS_REGISTERING, request.getStaffStatus());
        assertNotNull(repair1.getEndedAt());
        assertEquals(RepairCycleEndReason.NEW_PARTS, repair1.getEndReason());
        // القطعة المدفوعة والمعتمدة لا تُعدل ولا تُحذف ولا يُعاد تسعيرها
        assertThrows(ApiException.class,
                () -> partsService.deletePart(REQUEST_ID, working("Brake pads").getId(), technician));

        sendToPricing();
        pricingService.startPricing(REQUEST_ID, pricer);
        assertThrows(ApiException.class, () -> price(working("Brake pads"), 1));
        price(working("Spark plug"), 25);
        pricingService.finishPricing(REQUEST_ID, pricer);
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);
        RequestReport v2 = reports.get(reports.size() - 1);
        decide(v2, snapshot(v2, "Spark plug"), PartDecision.APPROVED);
        decide(v2, snapshot(v2, "Oil filter"), PartDecision.REJECTED);
        payWithWallet();

        PurchaseTaskDto second = flow.sendToPurchasing(REQUEST_ID, technician, null);
        // الشراء الثاني للقطع الجديدة فقط؛ الفحمات اشتُريت في الدورة الأولى
        assertEquals(List.of("Spark plug"), second.getParts().stream().map(PurchasePartDto::getName).toList());
        assertEquals(v2.getId(), second.getReportId());

        // الدورة السابقة محفوظة كما هي: التقرير والقرارات والمدفوعات والشراء والفواتير
        assertEquals(2, reports.size());
        assertTrue(v1.isSent());
        assertFalse(Boolean.TRUE.equals(v1.getLatest()));
        assertEquals(brakeQty, a(v1).getQuantity());
        assertEquals(brakePrice, a(v1).getFinalPrice());
        assertEquals(PartDecision.APPROVED, decisionOf(v1, a(v1)).getDecision());
        assertEquals(paidItems + 1, items.stream().filter(i -> i.getStatus() == PaymentItemStatus.PAID).count());
        PurchaseTask first = flowStore.purchaseTasks.get(0);
        assertSame(v1, first.getReport());
        assertTrue(first.isCompleted());
        assertEquals(2, flowStore.invoices.size());
        assertSame(repair1, flowStore.invoices.get(1).getRepairCycle());

        technician.getUser().setEmployee(technician);
        RequestCyclesDto history = flow.getCycles(REQUEST_ID, technician.getUser());
        assertEquals(2, history.getPricingCycles().size());
        assertEquals(2, history.getPurchaseTasks().size());
        assertEquals(1, history.getRepairCycles().size());
        assertEquals(1, history.getRepairCycles().get(0).getInvoiceCount());
    }

    @Test
    void t22_customerRejectingTheReportNotifiesThePricingEmployee() {
        RequestReport v1 = sentReportWithTwoParts();

        decideAll(v1, input(a(v1), PartDecision.REJECTED), input(b(v1), PartDecision.REJECTED));

        assertEquals(Boolean.FALSE, approvalOf(v1).getApproved());
        verify(notifications).sendForRequest(eq(pricer.getUser()), eq(NotificationType.QUOTATION_UPDATED),
                eq(NotificationCategory.QUOTATION), any(), eq("تم رفض التقرير"), anyString(), eq("Report rejected"),
                anyString(), anyString());
        // لا شيء معتمد ومدفوع → لا شراء
        assertThrows(ApiException.class, () -> flow.sendToPurchasing(REQUEST_ID, technician, null));
    }

    @Test
    void t23_invoicesAreVisibleOnlyToTheUploaderAndAdmin() {
        purchasing();
        flow.uploadPurchaseInvoice(REQUEST_ID, pdf("supplier-1"), null, pricer);
        RequestInvoice stored = flowStore.invoices.get(0);
        InvoiceService invoices = new InvoiceService(flowStore.invoiceRepo(), new InvoiceAccessPolicy(""),
                new InvoiceFileStorage(invoiceDir.toString()));

        User pricerUser = pricer.getUser();
        pricerUser.setEmployee(pricer);
        User technicianUser = technician.getUser();
        technicianUser.setEmployee(technician);
        User admin = new User();
        admin.setId(1);
        admin.setRole(UserRole.ADMIN);
        Employee support = employee(30, EmployeeRole.SUPPORT);
        support.getUser().setEmployee(support);

        assertArrayEquals("supplier-1".getBytes(), invoices.download(stored.getId(), pricerUser).getBody());
        assertArrayEquals("supplier-1".getBytes(), invoices.download(stored.getId(), admin).getBody());
        for (User denied : List.of(technicianUser, support.getUser(), customer.getUser())) {
            ApiException e = assertThrows(ApiException.class, () -> invoices.download(stored.getId(), denied));
            assertEquals(403, e.getStatus());
            assertThrows(ApiException.class, () -> invoices.get(stored.getId(), denied));
            if (denied.getEmployee() != null) {
                assertTrue(invoices.listForRequest(REQUEST_ID, denied).isEmpty());
            } else {
                // العميل لا يرى أي فاتورة أصلًا: يُرفض قبل البحث
                assertEquals(403, assertThrows(ApiException.class,
                        () -> invoices.listForRequest(REQUEST_ID, denied)).getStatus());
            }
        }
        assertEquals(1, invoices.listForRequest(REQUEST_ID, admin).size());

        // الفني يرى مهمة الشراء وعدد الفواتير دون تفاصيلها
        PurchaseTaskDto techView = flow.getCurrentPurchase(REQUEST_ID, technicianUser);
        assertEquals(1, techView.getInvoiceCount());
        assertTrue(techView.getInvoices().isEmpty());
        assertEquals(1, flow.getCurrentPurchase(REQUEST_ID, pricerUser).getInvoices().size());
        assertThrows(ApiException.class, () -> flow.getCurrentPurchase(REQUEST_ID, customer.getUser()));

        // موظف المالية مستقبلًا: دور موظف يُضاف للخاصية tears.invoices.viewer-employee-roles
        Employee financeLike = employee(40, EmployeeRole.ADMIN);
        financeLike.getUser().setEmployee(financeLike);
        financeLike.getUser().setRole(UserRole.EMPLOYEE);
        assertFalse(new InvoiceAccessPolicy("").canView(financeLike.getUser(), stored));
        assertTrue(new InvoiceAccessPolicy("ADMIN").canView(financeLike.getUser(), stored));
        // أدوار سير العمل لا تُمنح الاطلاع على كل الفواتير
        assertThrows(IllegalArgumentException.class, () -> new InvoiceAccessPolicy("TECHNICIAN"));
    }

    @Test
    void t24_existingPaidRecordsAreUntouchedByThePurchaseStep() {
        RequestReport v1 = sentReportWithTwoParts();
        decide(v1, a(v1), PartDecision.APPROVED);
        decide(v1, b(v1), PartDecision.REJECTED);
        payWithWallet();
        List<PaymentIntentPart> before = new ArrayList<>(items);
        List<RequestPartDecision> decisionsBefore = new ArrayList<>(decisions);

        flow.sendToPurchasing(REQUEST_ID, technician, null);
        flow.uploadPurchaseInvoice(REQUEST_ID, pdf("supplier-1"), null, pricer);
        flow.completePurchase(REQUEST_ID, pricer);

        assertEquals(before, items);
        assertEquals(decisionsBefore, decisions);
        assertEquals(1, intents.size());
        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertEquals(1, reports.size());
    }

    // =====================================================================
    // helpers
    // =====================================================================

    /** تقرير بقطعتين: A معتمدة ومدفوعة، B مرفوضة، ثم الإرسال للشراء. */
    // =====================================================================
    // p01-p13: الكوبون والمحفظة في كل مسارات الدفع (دفعة التقرير/القطع)
    // القطعة A وحدها = 350 + 15% = 402.50 ر.س (40,250 هللة)؛ كوبون SAVE10 = خصم 40.25
    // =====================================================================

    private Coupon stubReportCoupon(String code, double discount) {
        Coupon coupon = new Coupon();
        coupon.setCode(code);
        when(coupons.validate(eq(code), anyDouble(), any(), any(), eq(CouponStage.REPORT))).thenReturn(coupon);
        when(coupons.calculateDiscountAmount(same(coupon), anyDouble())).thenReturn(discount);
        return coupon;
    }

    private RequestReport approvedA() {
        RequestReport report = sentReportWithTwoParts();
        decide(report, a(report), PartDecision.APPROVED);
        decide(report, b(report), PartDecision.REJECTED);
        return report;
    }

    private String webhookBody(String paymentId, String status, int amount, String givenId) {
        return "{\"id\":\"" + paymentId + "\",\"status\":\"" + status + "\",\"amount\":" + amount
                + ",\"currency\":\"SAR\",\"metadata\":{\"givenId\":\"" + givenId + "\"}}";
    }

    @Test
    void p01_moyasarWithoutCoupon() {
        RequestReport report = approvedA();

        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, null, http);
        assertEquals(40_250, prepared.getAmount());
        assertEquals("MOYASAR", prepared.getPayment().getMethod());
        assertEquals(402.5, prepared.getPayment().getOriginalAmount());
        assertEquals(0.0, prepared.getPayment().getDiscountAmount());
        assertNull(prepared.getPayment().getCouponCode());

        moyasarPayment("pay_p1", "paid", 40_250, prepared.getGivenId());
        paymentService.confirmFinalMobilePayment(confirm(prepared.getPaymentAttemptId(), "pay_p1"), http);

        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(walletService);
    }

    @Test
    void p02_moyasarWithCouponChargesTheDiscountedAmountAndRecordsUsageOnlyAfterSuccess() {
        approvedA();
        stubReportCoupon("SAVE10", 40.25);

        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, " save10 ", http);
        assertEquals(36_225, prepared.getAmount(), "المبلغ لـ Moyasar بعد الخصم ويحسبه الخادم");
        assertEquals("SAVE10", prepared.getPayment().getCouponCode());
        assertEquals(40.25, prepared.getPayment().getDiscountAmount());
        assertEquals(362.25, prepared.getPayment().getFinalAmount());
        PaymentIntent intent = intents.get(0);
        assertEquals("SAVE10", intent.getCouponCode());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());

        // دفع بمبلغ غير المخصوم (تلاعب من التطبيق) يُرفض ولا يُسجل شيء
        moyasarPayment("pay_wrong", "paid", 40_250, prepared.getGivenId());
        assertThrows(ApiException.class, () -> paymentService.confirmFinalMobilePayment(
                confirm(prepared.getPaymentAttemptId(), "pay_wrong"), http));
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());

        moyasarPayment("pay_p2", "paid", 36_225, prepared.getGivenId());
        String body = webhookBody("pay_p2", "paid", 36_225, prepared.getGivenId());
        paymentService.handleWebhook("hook-token", body);
        // تكرار webhook والتأكيد من التطبيق بعده: معالجة واحدة واستخدام واحد
        paymentService.handleWebhook("hook-token", body);
        paymentService.confirmFinalMobilePayment(confirm(prepared.getPaymentAttemptId(), "pay_p2"), http);

        assertEquals(PaymentStatus.PAID, intent.getPaymentStatus());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), same(customer), same(request),
                eq(CouponStage.REPORT), eq("INTENT:" + intent.getId()), eq(40.25), eq(362.25));
    }

    @Test
    void p03_walletWithoutCoupon() {
        RequestReport report = approvedA();
        when(walletService.balanceHalalah(customer.getUser())).thenReturn(9_750);

        org.example.tears.OutDTO.RequestResponseDto result = paymentService.payFinalWithWallet(REQUEST_ID, null, http);

        verify(walletService).payFromWallet(same(customer.getUser()), eq(40_250), startsWith("FINAL-"));
        assertEquals("WALLET", result.getPayment().getMethod());
        assertEquals("PAID", result.getPayment().getStatus());
        assertEquals(9_750, result.getPayment().getWalletBalanceHalalah());
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        assertTrue(request.isFinalPaid());
    }

    @Test
    void p04_walletWithCouponDeductsTheDiscountedAmount() {
        approvedA();
        stubReportCoupon("SAVE10", 40.25);

        org.example.tears.OutDTO.RequestResponseDto result =
                paymentService.payFinalWithWallet(REQUEST_ID, "SAVE10", http);

        verify(walletService).payFromWallet(same(customer.getUser()), eq(36_225), anyString());
        assertEquals(40.25, result.getPayment().getDiscountAmount());
        assertEquals(36_225, result.getPayment().getFinalAmountHalalah());
        PaymentIntent intent = intents.get(0);
        assertEquals(PaymentMethod.WALLET, intent.getPaymentMethod());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), same(customer), same(request),
                eq(CouponStage.REPORT), eq("INTENT:" + intent.getId()), eq(40.25), eq(362.25));
    }

    @Test
    void p05_couponCoveringEverythingConfirmsWithoutGatewayOrWallet() {
        RequestReport report = approvedA();
        stubReportCoupon("FREE", 402.5);

        FinalMobilePaymentResponse mobile = paymentService.prepareFinalMobilePayment(REQUEST_ID, "FREE", http);

        assertEquals("PAID", mobile.getStatus());
        assertEquals(0, mobile.getAmount());
        assertNull(mobile.getGivenId(), "لا يُفتح Moyasar");
        assertEquals("COUPON", mobile.getPayment().getMethod());
        PaymentIntent intent = intents.get(0);
        assertEquals(PaymentStatus.PAID, intent.getPaymentStatus());
        assertEquals(0, intent.getInitialPaymentAmountHalalah());
        assertEquals("COUPON:" + intent.getId(), intent.getPaymentId());
        assertEquals(PaymentMethod.COUPON, intent.getPaymentMethod());
        assertEquals(PaymentMethod.COUPON, request.getNextPaymentMethod());
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons).recordPaidUsage(eq("FREE"), same(customer), same(request), eq(CouponStage.REPORT),
                eq("INTENT:" + intent.getId()), eq(402.5), eq(0.0));
        verifyNoInteractions(walletService, moyasar);
    }

    @Test
    void p05b_fullCouponOnCheckoutAndWalletPathsAlsoSkipsTheGateway() {
        approvedA();
        stubReportCoupon("FREE", 402.5);
        CheckoutResponse checkout = paymentService.createFinalCheckout(REQUEST_ID, "FREE", http);
        assertEquals(0, checkout.getAmount());
        assertNull(checkout.getCheckoutUrl());
        assertEquals("PAID", checkout.getPayment().getStatus());
        verifyNoInteractions(moyasar, walletService);
    }

    @Test
    void p06_moyasarFailureRecordsNothing() {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, "SAVE10", http);

        moyasarPayment("pay_bad", "failed", 36_225, prepared.getGivenId());
        assertThrows(ApiException.class, () -> paymentService.confirmFinalMobilePayment(
                confirm(prepared.getPaymentAttemptId(), "pay_bad"), http));

        assertEquals(PaymentStatus.FAILED, intents.get(0).getPaymentStatus());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(walletService);
        assertFalse(request.isFinalPaid());
    }

    @Test
    void p07_failedWebhookMarksTheAttemptFailedAndIsAcknowledged() {
        RequestReport report = approvedA();
        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, null, http);
        moyasarPayment("pay_f", "failed", 40_250, prepared.getGivenId());

        assertDoesNotThrow(() -> paymentService.handleWebhook("hook-token",
                webhookBody("pay_f", "failed", 40_250, prepared.getGivenId())));

        assertEquals(PaymentStatus.FAILED, intents.get(0).getPaymentStatus());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        // إشعار "failed" غير مؤكد من المزود لا يغيّر شيئًا
        FinalMobilePaymentResponse second = paymentService.prepareFinalMobilePayment(REQUEST_ID, null, http);
        moyasarPayment("pay_g", "paid", 40_250, second.getGivenId());
        paymentService.handleWebhook("hook-token", webhookBody("pay_g", "failed", 40_250, second.getGivenId()));
        assertEquals(PaymentStatus.INITIATED, intents.get(1).getPaymentStatus());
    }

    @Test
    void p08_invalidCouponCreatesNoAttemptAndChargesNothing() {
        approvedA();
        when(coupons.validate(eq("BAD"), anyDouble(), any(), any(), eq(CouponStage.REPORT)))
                .thenThrow(new ApiException("الكوبون غير صالح"));

        assertThrows(ApiException.class, () -> paymentService.prepareFinalMobilePayment(REQUEST_ID, "BAD", http));
        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, "BAD", http));
        assertThrows(ApiException.class, () -> paymentService.createFinalCheckout(REQUEST_ID, "BAD", http));

        assertTrue(intents.isEmpty());
        verifyNoInteractions(walletService, moyasar);
    }

    @Test
    void p09_insufficientWalletBalanceLeavesNoTrace() {
        approvedA();
        stubReportCoupon("SAVE10", 40.25);
        doThrow(new ApiException("رصيد المحفظة غير كافي"))
                .when(walletService).payFromWallet(any(), anyInt(), anyString());

        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, "SAVE10", http));

        assertTrue(intents.isEmpty());
        assertTrue(items.isEmpty());
        assertFalse(request.isFinalPaid());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void p10_duplicatePaymentRequestsDoNotCreateOrChargeTwice() {
        approvedA();
        FinalMobilePaymentResponse first = paymentService.prepareFinalMobilePayment(REQUEST_ID, null, http);
        FinalMobilePaymentResponse again = paymentService.prepareFinalMobilePayment(REQUEST_ID, null, http);
        assertEquals(first.getPaymentAttemptId(), again.getPaymentAttemptId());
        assertEquals(1, intents.size());
        // محاولة داخل التطبيق قائمة: لا دفع محفظة موازٍ لنفس القطع
        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, null, http));
        verifyNoInteractions(walletService);
    }

    @Test
    void p10b_secondWalletPaymentAfterSuccessHasNothingToCharge() {
        approvedA();
        paymentService.payFinalWithWallet(REQUEST_ID, null, http);
        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, null, http));
        verify(walletService, times(1)).payFromWallet(any(), anyInt(), anyString());
    }

    @Test
    void p11_anotherCustomerCannotPayOrConfirmThisRequest() {
        approvedA();
        assertThrows(ApiException.class, () -> paymentService.prepareFinalMobilePayment(REQUEST_ID, null, otherHttp));
        assertThrows(ApiException.class, () -> paymentService.payFinalWithWallet(REQUEST_ID, null, otherHttp));
        FinalMobilePaymentResponse prepared = paymentService.prepareFinalMobilePayment(REQUEST_ID, null, http);
        moyasarPayment("pay_o", "paid", 40_250, prepared.getGivenId());
        assertThrows(ApiException.class, () -> paymentService.confirmFinalMobilePayment(
                confirm(prepared.getPaymentAttemptId(), "pay_o"), otherHttp));
        assertEquals(PaymentStatus.INITIATED, intents.get(0).getPaymentStatus());
        verifyNoInteractions(walletService);
    }

    @Test
    void p12_initialCouponIsTriedOnTheReportOnlyWhenNoCodeIsEnteredAndStagesStaySeparate() {
        approvedA();
        Coupon initial = stubReportCoupon("INIT5", 20.0);
        request.setCoupon(initial);
        stubReportCoupon("SAVE10", 40.25);

        FinalMobilePaymentResponse fallback = paymentService.prepareFinalMobilePayment(REQUEST_ID, null, http);
        assertEquals(38_250, fallback.getAmount());
        assertEquals("INIT5", fallback.getPayment().getCouponCode());
        paymentService.cancelFinalPayment(fallback.getPaymentAttemptId(), http);

        FinalMobilePaymentResponse entered = paymentService.prepareFinalMobilePayment(REQUEST_ID, "SAVE10", http);
        assertEquals(36_225, entered.getAmount(), "الكود المدخل يتقدم على كوبون الدفعة الأولية");
        // الدفعة النهائية تتحقق دائمًا بمرحلة REPORT وليس SERVICE
        verify(coupons, never()).validate(anyString(), anyDouble(), any(), any(), eq(CouponStage.SERVICE));
    }

    // =====================================================================
    // e01-e08: من الـEndpoint الفعلي (HTTP) لا من الخدمة مباشرة
    // مسار الموبايل: prepare → التطبيق ينشئ الدفعة بـ Moyasar SDK بالمبلغ المرجع → confirm / webhook
    // =====================================================================

    private org.springframework.test.web.servlet.MockMvc endpoints() {
        when(authService.getAuthenticatedUser(any(HttpServletRequest.class))).thenAnswer(i -> {
            HttpServletRequest r = i.getArgument(0);
            if (r == otherHttp || "other".equals(r.getHeader("X-Test-User"))) {
                return otherCustomer.getUser();
            }
            return customer.getUser();
        });
        return org.springframework.test.web.servlet.setup.MockMvcBuilders
                .standaloneSetup(new org.example.tears.Controller.PaymentIntentController(paymentService),
                        new org.example.tears.Controller.WalletController(walletService, authService, paymentService))
                .setControllerAdvice(new org.example.tears.Advise.AdviseController(),
                        new org.example.tears.Advise.ApiMessageResponseAdvice())
                .defaultRequest(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")
                        .accept(org.springframework.http.MediaType.APPLICATION_JSON))
                .build();
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postJson(String url, String json) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(json);
    }

    private static com.fasterxml.jackson.databind.JsonNode json(org.springframework.test.web.servlet.MvcResult r)
            throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static final String PAY = "/api/v1/tears/payment";

    @Test
    void e01_mobileFinalPaymentWithCouponEndToEndThroughTheEndpoints() throws Exception {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        var mvc = endpoints();

        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "save10"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn());
        assertEquals(36_225, prepared.get("amount").asInt(), "المبلغ الذي يمرره التطبيق لـ Moyasar بعد الخصم");
        assertEquals("SAR", prepared.get("currency").asText());
        assertEquals("MOYASAR", prepared.at("/payment/method").asText());
        assertEquals("FINAL", prepared.at("/payment/stage").asText());
        assertEquals(402.5, prepared.at("/payment/originalAmount").asDouble());
        assertEquals(40.25, prepared.at("/payment/discountAmount").asDouble());
        assertEquals(36_225, prepared.at("/payment/finalAmountHalalah").asInt());
        assertEquals("SAVE10", prepared.at("/payment/couponCode").asText());
        int attempt = prepared.get("paymentAttemptId").asInt();
        String givenId = prepared.get("givenId").asText();
        verify(moyasar, never()).postForEntity(anyString(), any(), eq(Map.class));
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());

        // التطبيق أنشأ الدفعة بـ SDK بالمبلغ المرجع وبـ metadata.givenId، ثم يؤكد بمعرّف الدفعة
        moyasarPayment("pay_e1", "paid", 36_225, givenId);
        var confirmed = json(mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_e1\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn());
        assertEquals("PAID", confirmed.at("/payment/status").asText());
        assertEquals("pay_e1", confirmed.at("/payment/paymentReference").asText());

        // webhook لنفس الدفعة (مرتين) بعد التأكيد: يُقبل ولا يكرر شيئًا
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/webhook", webhookBody("pay_e1", "paid", 36_225, givenId))
                            .header("X-Moyasar-Token", "hook-token"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }

        PaymentIntent intent = intents.get(0);
        assertEquals(PaymentStatus.PAID, intent.getPaymentStatus());
        assertEquals("pay_e1", intent.getPaymentId());
        assertTrue(request.isFinalPaid());
        assertEquals("pay_e1", request.getFinalTransactionId());
        assertEquals(PaymentStatus.PAID, request.getNextPaymentStatus());
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), same(customer), same(request),
                eq(CouponStage.REPORT), eq("INTENT:" + intent.getId()), eq(40.25), eq(362.25));
        verifyNoInteractions(walletService);
    }

    @Test
    void e02_webhookAloneCompletesAMobilePaymentWhenTheAppNeverConfirms() throws Exception {
        approvedA();
        stubReportCoupon("SAVE10", 40.25);
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10")).andReturn());
        String givenId = prepared.get("givenId").asText();

        moyasarPayment("pay_e2", "paid", 36_225, givenId);
        mvc.perform(postJson(PAY + "/webhook", webhookBody("pay_e2", "paid", 36_225, givenId))
                        .header("X-Moyasar-Token", "hook-token"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertTrue(request.isFinalPaid());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.REPORT),
                anyString(), anyDouble(), anyDouble());

        // webhook بتوكن خاطئ يُرفض
        int code = mvc.perform(postJson(PAY + "/webhook", webhookBody("pay_e2", "paid", 36_225, givenId))
                .header("X-Moyasar-Token", "wrong")).andReturn().getResponse().getStatus();
        assertNotEquals(200, code);
    }

    @Test
    void e03_mobileConfirmWithTheUndiscountedAmountOrAFailedPaymentChangesNothing() throws Exception {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10")).andReturn());
        int attempt = prepared.get("paymentAttemptId").asInt();
        String givenId = prepared.get("givenId").asText();

        moyasarPayment("pay_full", "paid", 40_250, givenId);
        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_full\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.success").value(false));

        moyasarPayment("pay_fail", "failed", 36_225, givenId);
        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_fail\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());

        assertNotEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertFalse(request.isFinalPaid());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void e04_walletFinalPaymentFromTheMobileWalletEndpointNeverTouchesMoyasar() throws Exception {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        when(walletService.balanceHalalah(customer.getUser())).thenReturn(63_775);
        var mvc = endpoints();

        var paid = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/tears/wallet/final/" + REQUEST_ID).param("couponCode", "SAVE10"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn());

        verify(walletService).payFromWallet(same(customer.getUser()), eq(36_225), startsWith("FINAL-"));
        assertEquals("WALLET", paid.at("/payment/method").asText());
        assertEquals("PAID", paid.at("/payment/status").asText());
        assertEquals(63_775, paid.at("/payment/walletBalanceHalalah").asInt());
        assertEquals(36_225, paid.at("/payment/finalAmountHalalah").asInt());
        assertTrue(request.isFinalPaid());
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.REPORT),
                anyString(), eq(40.25), eq(362.25));
        verifyNoInteractions(moyasar);
    }

    @Test
    void e05_insufficientWalletBalanceFromTheEndpointLeavesNoTrace() throws Exception {
        approvedA();
        doThrow(new ApiException("رصيد المحفظة غير كافي"))
                .when(walletService).payFromWallet(any(), anyInt(), anyString());
        endpoints().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/tears/wallet/final/" + REQUEST_ID)
                        .header("Accept-Language", "en"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.messageKey")
                        .value("INSUFFICIENT_WALLET_BALANCE"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message")
                        .value("Insufficient wallet balance"));
        assertTrue(intents.isEmpty());
        assertFalse(request.isFinalPaid());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void e06_invalidCouponAndForeignCustomerAreRejectedAtTheEndpoint() throws Exception {
        approvedA();
        when(coupons.validate(eq("BAD"), anyDouble(), any(), any(), eq(CouponStage.REPORT)))
                .thenThrow(new ApiException("الكوبون غير صالح"));
        var mvc = endpoints();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "BAD"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        int foreign = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).header("X-Test-User", "other"))
                .andReturn().getResponse().getStatus();
        assertTrue(foreign >= 400);
        int foreignWallet = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/tears/wallet/final/" + REQUEST_ID).header("X-Test-User", "other"))
                .andReturn().getResponse().getStatus();
        assertTrue(foreignWallet >= 400);
        assertTrue(intents.isEmpty());
        verifyNoInteractions(walletService, moyasar);
    }

    @Test
    void e07_swaggerInvoicePathSendsTheDiscountedAmountToMoyasarAndStillWorks() throws Exception {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        when(moyasar.postForEntity(eq("https://api.moyasar.com/v1/invoices"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", "inv_e7", "url", "https://checkout.moyasar.com/inv_e7")));
        var mvc = endpoints();

        var checkout = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/requests/" + REQUEST_ID + "/final-payment").param("couponCode", "SAVE10"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn());
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<HttpEntity<Map<String, Object>>> sent =
                org.mockito.ArgumentCaptor.forClass((Class) HttpEntity.class);
        verify(moyasar).postForEntity(eq("https://api.moyasar.com/v1/invoices"), sent.capture(), eq(Map.class));
        assertEquals(36_225, sent.getValue().getBody().get("amount"), "المبلغ المرسل فعليًا لـ Moyasar");
        assertEquals("https://checkout.moyasar.com/inv_e7", checkout.get("checkoutUrl").asText());
        assertEquals(36_225, checkout.get("amount").asInt());

        moyasarInvoice("inv_e7", "paid", 36_225, "pay_inv7");
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/final/callback", "{\"id\":\"inv_e7\",\"status\":\"paid\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.REPORT),
                anyString(), anyDouble(), anyDouble());
    }

    @Test
    void e08_fullCouponFromTheMobileEndpointConfirmsWithoutGateway() throws Exception {
        approvedA();
        stubReportCoupon("FREE", 402.5);
        endpoints().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "FREE"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.status").value("PAID"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.amount").value(0))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.payment.method").value("COUPON"));
        assertTrue(request.isFinalPaid());
        verifyNoInteractions(moyasar, walletService);
    }

    @Test
    void e09_officialMoyasarWebhookShapeWithSecretInTheBodyIsProcessed() throws Exception {
        approvedA();
        stubReportCoupon("SAVE10", 40.25);
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10")).andReturn());
        String givenId = prepared.get("givenId").asText();
        moyasarPayment("pay_e9", "paid", 36_225, givenId);

        // حدث التحقق من الـwebhook: يُستلم دون أي تغيير
        mvc.perform(postJson(PAY + "/webhook", "{\"id\":\"evt_v\",\"type\":\"webhook_verification\","
                        + "\"secret_token\":\"hook-token\",\"data\":{\"verification_code\":\"123\"}}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        // سر خاطئ في الجسم يُرفض
        int bad = mvc.perform(postJson(PAY + "/webhook", "{\"type\":\"payment_paid\",\"secret_token\":\"nope\",\"data\":"
                + webhookBody("pay_e9", "paid", 36_225, givenId) + "}")).andReturn().getResponse().getStatus();
        assertNotEquals(200, bad);
        assertEquals(PaymentStatus.INITIATED, intents.get(0).getPaymentStatus());

        String official = "{\"id\":\"evt_1\",\"type\":\"payment_paid\",\"created_at\":\"2026-12-10T10:00:00Z\","
                + "\"secret_token\":\"hook-token\",\"account_name\":\"Tears\",\"live\":false,\"data\":"
                + webhookBody("pay_e9", "paid", 36_225, givenId) + "}";
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/webhook", official))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }
        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertTrue(request.isFinalPaid());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.REPORT),
                anyString(), anyDouble(), anyDouble());
    }

    // =====================================================================
    // e10-e14: التحقق من الـwebhook (webhook_verification) عبر Moyasar API
    // =====================================================================

    private static final String HOOK_ID = "c4bc247d-5288-4673-9b40-39c082ac7fbb";
    private static final String VERIFY_URL = "https://api.moyasar.com/v1/webhooks/" + HOOK_ID + "/verify";

    private String verificationEvent(String secret, String webhookId, String code) {
        return "{\"id\":\"7a1f0e3c-5d2b-4c8e-9f61-2b8d4f0a9c13\",\"type\":\"webhook_verification\","
                + "\"created_at\":\"2026-12-17T10:05:12Z\",\"secret_token\":\"" + secret + "\",\"account_name\":\"Tears\","
                + "\"data\":{\"webhook_id\":\"" + webhookId + "\",\"verification_code\":\"" + code + "\"}}";
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void e10_webhookVerificationCallsMoyasarVerifyWithCodeAndSecretKey(
            org.springframework.boot.test.system.CapturedOutput output) {
        when(moyasar.exchange(eq(VERIFY_URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", HOOK_ID, "verified", true)));

        assertDoesNotThrow(() -> paymentService.handleWebhook(null, verificationEvent("hook-token", HOOK_ID, "482913")));

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<HttpEntity<Map<String, String>>> sent = org.mockito.ArgumentCaptor.forClass(HttpEntity.class);
        verify(moyasar, times(1)).exchange(eq(VERIFY_URL), eq(HttpMethod.POST), sent.capture(), eq(Map.class));
        assertEquals(Map.of("code", "482913"), sent.getValue().getBody());
        String auth = sent.getValue().getHeaders().getFirst("Authorization");
        assertEquals("Basic " + Base64.getEncoder().encodeToString("sk_test:".getBytes()), auth);
        // لا استدعاء آخر لـMoyasar (لا قراءة دفعات) ولا محاولات دفع
        verifyNoMoreInteractions(moyasar);
        assertTrue(intents.isEmpty());
        // لا يُسجَّل الرمز ولا السر ولا المفتاح
        assertTrue(output.getAll().contains("Moyasar webhook " + HOOK_ID + " verified"));
        assertFalse(output.getAll().contains("482913"));
        assertFalse(output.getAll().contains("hook-token"));
        assertFalse(output.getAll().contains("sk_test"));
    }

    @Test
    void e11_webhookVerificationWithWrongSecretIsRejectedWithoutCallingMoyasar() {
        assertThrows(ApiException.class,
                () -> paymentService.handleWebhook(null, verificationEvent("nope", HOOK_ID, "482913")));
        verifyNoInteractions(moyasar);
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void e12_moyasarRejectingTheCodeIsNotTreatedAsVerified(org.springframework.boot.test.system.CapturedOutput output) {
        when(moyasar.exchange(eq(VERIFY_URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenThrow(org.springframework.web.client.HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "Bad Request", null,
                        "{\"type\":\"webhook_verification_invalid\",\"message\":\"Invalid code\"}".getBytes(), null));

        assertDoesNotThrow(() -> paymentService.handleWebhook(null, verificationEvent("hook-token", HOOK_ID, "111111")));

        assertTrue(output.getAll().contains("verification rejected: status 400 type webhook_verification_invalid"));
        assertFalse(output.getAll().contains(HOOK_ID + " verified"));
        assertFalse(output.getAll().contains("111111"));
        verify(moyasar, times(1)).exchange(eq(VERIFY_URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class));
        verifyNoMoreInteractions(moyasar);
        assertTrue(intents.isEmpty());
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void e13_moyasarReplyWithoutVerifiedTrueIsNotTreatedAsVerified(org.springframework.boot.test.system.CapturedOutput output) {
        when(moyasar.exchange(eq(VERIFY_URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", HOOK_ID, "verified", false)));

        paymentService.handleWebhook(null, verificationEvent("hook-token", HOOK_ID, "482913"));

        assertTrue(output.getAll().contains("verification not confirmed"));
        assertFalse(output.getAll().contains(HOOK_ID + " verified"));
    }

    @Test
    void e14_malformedWebhookIdOrCodeNeverReachesMoyasar() {
        paymentService.handleWebhook(null, verificationEvent("hook-token", "../payments/x", "482913"));
        paymentService.handleWebhook(null, verificationEvent("hook-token", HOOK_ID, "48a913"));
        paymentService.handleWebhook(null, "{\"type\":\"webhook_verification\",\"secret_token\":\"hook-token\"}");
        verifyNoInteractions(moyasar);
    }

    // =====================================================================
    // x01-x04: القرار الأول — محاولة الدفعة النهائية المنتهية (من الـEndpoint)
    // =====================================================================

    private static final String EXPIRED_KEY = "PAYMENT_ATTEMPT_EXPIRED_START_NEW";

    @Test
    void x01_expiredFinalAttemptIsRejectedAndANewAttemptRecalculatesAndPays() throws Exception {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        var mvc = endpoints();
        var old = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10")).andReturn());
        int oldAttempt = old.get("paymentAttemptId").asInt();
        intents.get(0).setExpiresAt(TimeUtil.now().minusMinutes(1));

        // نجاح مؤكد من Moyasar لكن المحاولة منتهية: يُرفض مرتين، ويُعلَّم للمراجعة دون تأكيد
        moyasarPayment("pay_late", "paid", 36_225, old.get("givenId").asText());
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/mobile/final/confirm",
                            "{\"paymentAttemptId\":" + oldAttempt + ",\"paymentId\":\"pay_late\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.messageKey")
                            .value(EXPIRED_KEY));
        }
        PaymentIntent expired = intents.get(0);
        assertEquals(PaymentStatus.EXPIRED, expired.getPaymentStatus());
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_late", expired.getPricingMessage());
        assertFalse(request.isFinalPaid());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());

        // محاولة جديدة: الكوبون يُتحقق منه ويُحسب من جديد، ثم الدفع ينجح مرة واحدة
        var fresh = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn());
        int freshAttempt = fresh.get("paymentAttemptId").asInt();
        assertNotEquals(oldAttempt, freshAttempt);
        verify(coupons, times(2)).validate(eq("SAVE10"), anyDouble(), any(), any(), eq(CouponStage.REPORT));
        moyasarPayment("pay_new", "paid", 36_225, fresh.get("givenId").asText());
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/mobile/final/confirm",
                            "{\"paymentAttemptId\":" + freshAttempt + ",\"paymentId\":\"pay_new\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }
        assertTrue(request.isFinalPaid());
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.REPORT),
                eq("INTENT:" + freshAttempt), anyDouble(), anyDouble());
        // المحاولة القديمة لا تُعاد للحياة بعد نجاح الجديدة
        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + oldAttempt + ",\"paymentId\":\"pay_late\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        assertEquals(1, items.stream().filter(i -> sourceOf(a(report)).equals(i.getSettledPartId())).count());
    }

    @Test
    void x02_webhookForAnExpiredFinalAttemptIsAcknowledgedButConfirmsNothing() throws Exception {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10")).andReturn());
        String givenId = prepared.get("givenId").asText();
        intents.get(0).setExpiresAt(TimeUtil.now().minusMinutes(1));
        moyasarPayment("pay_wh", "paid", 36_225, givenId);

        String official = "{\"type\":\"payment_paid\",\"secret_token\":\"hook-token\",\"data\":"
                + webhookBody("pay_wh", "paid", 36_225, givenId) + "}";
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/webhook", official))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }

        assertEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_wh", intents.get(0).getPricingMessage());
        assertFalse(request.isFinalPaid());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void x03_invoiceCallbackForAnExpiredFinalAttemptConfirmsNothing() throws Exception {
        RequestReport report = approvedA();
        when(moyasar.postForEntity(eq("https://api.moyasar.com/v1/invoices"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", "inv_x3", "url", "https://checkout.moyasar.com/inv_x3")));
        var mvc = endpoints();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/requests/" + REQUEST_ID + "/final-payment"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        intents.get(0).setExpiresAt(TimeUtil.now().minusMinutes(1));
        moyasarInvoice("inv_x3", "paid", 40_250, "pay_inv_x3");

        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/final/callback", "{\"id\":\"inv_x3\",\"status\":\"paid\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }

        assertEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_inv_x3", intents.get(0).getPricingMessage());
        assertFalse(request.isFinalPaid());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
    }

    @Test
    void x04_expiredAttemptWithoutASuccessfulPaymentIsNotFlaggedForRefund() throws Exception {
        approvedA();
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID)).andReturn());
        int attempt = prepared.get("paymentAttemptId").asInt();
        intents.get(0).setExpiresAt(TimeUtil.now().minusMinutes(1));
        moyasarPayment("pay_none", "initiated", 40_250, prepared.get("givenId").asText());

        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_none\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());

        assertNotEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertFalse(String.valueOf(intents.get(0).getPricingMessage()).startsWith("PAID_AFTER_EXPIRY"));
        assertFalse(request.isFinalPaid());
    }

    // ======== الانتهاء يُحكم بوقت نجاح الدفعة لدى Moyasar (updated_at) لا بوقت وصول الإشعار ========

    private static String moyasarUtc(LocalDateTime riyadh) {
        // صيغة Moyasar: UTC بأجزاء الثانية، مثل 2026-12-12T07:05:00.000Z
        return riyadh.atZone(java.time.ZoneId.of("Asia/Riyadh")).toInstant()
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString().replace("Z", ".000Z");
    }

    private void moyasarPaymentAt(String paymentId, int amount, String givenId, LocalDateTime paidAtRiyadh) {
        Map<String, Object> payment = new HashMap<>();
        payment.put("id", paymentId);
        payment.put("status", "paid");
        payment.put("amount", amount);
        payment.put("currency", "SAR");
        payment.put("metadata", Map.of("givenId", givenId));
        payment.put("created_at", moyasarUtc(paidAtRiyadh.minusSeconds(40)));
        payment.put("updated_at", moyasarUtc(paidAtRiyadh));
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/payments/" + paymentId), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(payment));
    }

    @Test
    void y01_paymentPaidBeforeExpiryIsAcceptedWhenTheWebhookArrivesLateEvenIfTheAttemptWasMarkedExpired() throws Exception {
        RequestReport report = approvedA();
        stubReportCoupon("SAVE10", 40.25);
        var mvc = endpoints();
        var old = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10")).andReturn());
        int oldAttempt = old.get("paymentAttemptId").asInt();
        String givenId = old.get("givenId").asText();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(2);
        intents.get(0).setExpiresAt(expiresAt);

        // العميل فتح صفحة الدفع من جديد بعد المهلة: المحاولة القديمة تُعلَّم EXPIRED محليًا
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/mobile/final/prepare/" + REQUEST_ID).param("couponCode", "SAVE10"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        assertEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());

        // الدفعة نجحت لدى Moyasar قبل الانتهاء بدقيقة، والإشعار وصل الآن (بعد المهلة) مرتين
        moyasarPaymentAt("pay_early", 36_225, givenId, expiresAt.minusMinutes(1));
        String official = "{\"type\":\"payment_paid\",\"secret_token\":\"hook-token\",\"data\":"
                + webhookBody("pay_early", "paid", 36_225, givenId) + "}";
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/webhook", official))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }

        PaymentIntent accepted = intents.get(0);
        assertEquals(PaymentStatus.PAID, accepted.getPaymentStatus());
        assertFalse(String.valueOf(accepted.getPricingMessage()).startsWith("PAID_AFTER_EXPIRY"));
        assertTrue(request.isFinalPaid());
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
        verify(coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.REPORT),
                eq("INTENT:" + oldAttempt), anyDouble(), anyDouble());
    }

    @Test
    void y02_paymentPaidAfterExpiryIsRejectedEvenIfTheAttemptWasNeverMarkedExpired() throws Exception {
        RequestReport report = approvedA();
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID)).andReturn());
        int attempt = prepared.get("paymentAttemptId").asInt();
        String givenId = prepared.get("givenId").asText();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(3);
        intents.get(0).setExpiresAt(expiresAt);
        assertNotEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());

        // نجحت بعد الانتهاء بدقيقة: confirm مرفوض، و webhook يُستلم دون تأكيد
        moyasarPaymentAt("pay_after", 40_250, givenId, expiresAt.plusMinutes(1));
        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_after\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.messageKey")
                        .value(EXPIRED_KEY));
        mvc.perform(postJson(PAY + "/webhook", "{\"type\":\"payment_paid\",\"secret_token\":\"hook-token\",\"data\":"
                        + webhookBody("pay_after", "paid", 40_250, givenId) + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_after", intents.get(0).getPricingMessage());
        assertFalse(request.isFinalPaid());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
    }

    @Test
    void y03_lateMobileConfirmAndInvoiceCallbackAcceptAPaymentPaidBeforeExpiry() throws Exception {
        // confirm من التطبيق وصل بعد المهلة لدفعة نجحت قبلها
        approvedA();
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID)).andReturn());
        int attempt = prepared.get("paymentAttemptId").asInt();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(1);
        intents.get(0).setExpiresAt(expiresAt);
        moyasarPaymentAt("pay_slow", 40_250, prepared.get("givenId").asText(), expiresAt.minusSeconds(30));

        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_slow\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        assertTrue(request.isFinalPaid());
        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
    }

    @Test
    void y04_lateInvoiceCallbackAcceptsAnInvoicePaidBeforeExpiry() throws Exception {
        approvedA();
        when(moyasar.postForEntity(eq("https://api.moyasar.com/v1/invoices"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", "inv_y4", "url", "https://checkout.moyasar.com/inv_y4")));
        var mvc = endpoints();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(PAY + "/requests/" + REQUEST_ID + "/final-payment"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(1);
        intents.get(0).setExpiresAt(expiresAt);
        Map<String, Object> invoice = new HashMap<>();
        invoice.put("id", "inv_y4");
        invoice.put("status", "paid");
        invoice.put("amount", 40_250);
        invoice.put("currency", "SAR");
        invoice.put("payments", List.of(Map.of("id", "pay_inv_y4", "status", "paid", "amount", 40_250,
                "currency", "SAR", "updated_at", moyasarUtc(expiresAt.minusMinutes(2)))));
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/invoices/inv_y4"), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(invoice));

        mvc.perform(postJson(PAY + "/final/callback", "{\"id\":\"inv_y4\",\"status\":\"paid\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertTrue(request.isFinalPaid());
        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertFalse(String.valueOf(intents.get(0).getPricingMessage()).startsWith("PAID_AFTER_EXPIRY"));
    }

    private void moyasarPaymentTimes(String paymentId, int amount, String givenId, String createdAt, String updatedAt) {
        Map<String, Object> payment = new HashMap<>();
        payment.put("id", paymentId);
        payment.put("status", "paid");
        payment.put("amount", amount);
        payment.put("currency", "SAR");
        payment.put("metadata", Map.of("givenId", givenId));
        if (createdAt != null) {
            payment.put("created_at", createdAt);
        }
        if (updatedAt != null) {
            payment.put("updated_at", updatedAt);
        }
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/payments/" + paymentId), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(payment));
    }

    private String paidEvent(String paymentId, int amount, String givenId, String eventCreatedAt) {
        return "{\"id\":\"evt_" + paymentId + "\",\"type\":\"payment_paid\",\"created_at\":\"" + eventCreatedAt
                + "\",\"secret_token\":\"hook-token\",\"data\":" + webhookBody(paymentId, "paid", amount, givenId) + "}";
    }

    private int prepareExpiredFinalAttempt(org.springframework.test.web.servlet.MockMvc mvc, LocalDateTime expiresAt,
                                           String[] givenIdOut) throws Exception {
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID)).andReturn());
        intents.get(0).setExpiresAt(expiresAt);
        givenIdOut[0] = prepared.get("givenId").asText();
        return prepared.get("paymentAttemptId").asInt();
    }

    @Test
    void y07_webhookEventTimeAcceptsAPaymentPaidBeforeExpiryWhoseUpdatedAtMovedLater() throws Exception {
        approvedA();
        var mvc = endpoints();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(5);
        String[] givenId = new String[1];
        prepareExpiredFinalAttempt(mvc, expiresAt, givenId);
        // الدفعة نجحت قبل الانتهاء بدقيقة، ثم تحدّثت بعده (updated_at تحرّك)؛ غلاف payment_paid يحمل وقت النجاح
        moyasarPaymentTimes("pay_moved", 40_250, givenId[0],
                moyasarUtc(expiresAt.minusMinutes(2)), moyasarUtc(expiresAt.plusMinutes(3)));

        mvc.perform(postJson(PAY + "/webhook", paidEvent("pay_moved", 40_250, givenId[0],
                        moyasarUtc(expiresAt.minusMinutes(1)))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertTrue(request.isFinalPaid());
    }

    @Test
    void y08_lateAppConfirmWithoutEventTimeRejectsAPaymentUpdatedAfterExpiryForReview() throws Exception {
        // حد معروف: بلا غلاف webhook، updated_at المتحرّك بعد المهلة يؤدي إلى رفض آمن (مراجعة/استرداد) لا قبول
        RequestReport report = approvedA();
        var mvc = endpoints();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(5);
        String[] givenId = new String[1];
        int attempt = prepareExpiredFinalAttempt(mvc, expiresAt, givenId);
        moyasarPaymentTimes("pay_upd", 40_250, givenId[0],
                moyasarUtc(expiresAt.minusMinutes(2)), moyasarUtc(expiresAt.plusMinutes(3)));

        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_upd\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.messageKey")
                        .value(EXPIRED_KEY));
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_upd", intents.get(0).getPricingMessage());
        assertEquals(PartPaymentStatus.UNPAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
    }

    @Test
    void y09_eventTimeEarlierThanThePaymentItselfIsIgnoredSoALatePaymentStaysRejected() throws Exception {
        approvedA();
        var mvc = endpoints();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(5);
        String[] givenId = new String[1];
        prepareExpiredFinalAttempt(mvc, expiresAt, givenId);
        // الدفعة أُنشئت ونجحت بعد الانتهاء؛ وقت غلاف أقدم من إنشاء الدفعة (مزوّر/غير منطقي) لا يُعتد به
        moyasarPaymentTimes("pay_forged", 40_250, givenId[0],
                moyasarUtc(expiresAt.plusSeconds(30)), moyasarUtc(expiresAt.plusMinutes(1)));

        mvc.perform(postJson(PAY + "/webhook", paidEvent("pay_forged", 40_250, givenId[0],
                        moyasarUtc(expiresAt.minusMinutes(10)))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertEquals(PaymentStatus.EXPIRED, intents.get(0).getPaymentStatus());
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_forged", intents.get(0).getPricingMessage());
        assertFalse(request.isFinalPaid());
    }

    @Test
    void y10_unknownTimeFallsBackToArrivalAndRejectsThenProofOfEarlyPaymentAcceptsAndClearsTheReviewFlag() throws Exception {
        approvedA();
        var mvc = endpoints();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(5);
        String[] givenId = new String[1];
        prepareExpiredFinalAttempt(mvc, expiresAt, givenId);

        // وقت غير مفهوم: لا قبول بسبب الرجوع لوقت الوصول (الإشعار وصل بعد المهلة)
        moyasarPaymentTimes("pay_fmt", 40_250, givenId[0], null, "12/12/2026 10:00");
        String legacy = "{\"type\":\"payment_paid\",\"secret_token\":\"hook-token\",\"data\":"
                + webhookBody("pay_fmt", "paid", 40_250, givenId[0]) + "}";
        mvc.perform(postJson(PAY + "/webhook", legacy))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        assertEquals("PAID_AFTER_EXPIRY_REVIEW:pay_fmt", intents.get(0).getPricingMessage());
        assertFalse(request.isFinalPaid());

        // إعادة إرسال Moyasar بوقت مفهوم يثبت النجاح قبل الانتهاء: تُقبل وتخرج من قائمة المراجعة
        moyasarPaymentTimes("pay_fmt", 40_250, givenId[0],
                moyasarUtc(expiresAt.minusMinutes(2)), moyasarUtc(expiresAt.minusMinutes(1)));
        for (int i = 0; i < 2; i++) {
            mvc.perform(postJson(PAY + "/webhook", legacy))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }
        assertEquals(PaymentStatus.PAID, intents.get(0).getPaymentStatus());
        assertNull(intents.get(0).getPricingMessage());
        assertTrue(request.isFinalPaid());
    }

    @Test
    void y11_oldWebhookAfterANewAttemptWasPaidSettlesNothingTwiceAndFlagsTheDuplicateForRefund() throws Exception {
        RequestReport report = approvedA();
        var mvc = endpoints();
        LocalDateTime expiresAt = TimeUtil.now().minusMinutes(5);
        String[] oldGiven = new String[1];
        prepareExpiredFinalAttempt(mvc, expiresAt, oldGiven);

        var fresh = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID)).andReturn());
        int freshAttempt = fresh.get("paymentAttemptId").asInt();
        moyasarPayment("pay_new", "paid", 40_250, fresh.get("givenId").asText());
        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + freshAttempt + ",\"paymentId\":\"pay_new\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        assertTrue(request.isFinalPaid());

        // إشعار المحاولة القديمة (نجحت قبل انتهائها) يصل الآن: يُقبل دون احتساب القطعة مرتين
        moyasarPaymentTimes("pay_old", 40_250, oldGiven[0],
                moyasarUtc(expiresAt.minusMinutes(2)), moyasarUtc(expiresAt.minusMinutes(1)));
        mvc.perform(postJson(PAY + "/webhook", paidEvent("pay_old", 40_250, oldGiven[0],
                        moyasarUtc(expiresAt.minusMinutes(1)))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertEquals("DUPLICATE_PARTS_REQUIRE_REFUND:1", intents.get(0).getPricingMessage());
        assertEquals(1, items.stream().filter(i -> sourceOf(a(report)).equals(i.getSettledPartId())).count());
        assertEquals(PartPaymentStatus.PAID,
                item(approvalService.getCurrentReport(REQUEST_ID, customer), a(report)).getPaymentStatus());
    }

    @Test
    void v02_finalAttemptIsValidForTenMinutesAndStillConfirmsAfterNine() throws Exception {
        approvedA();
        var mvc = endpoints();
        var prepared = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(PAY + "/mobile/final/prepare/" + REQUEST_ID)).andReturn());
        PaymentIntent intent = intents.get(0);
        long seconds = java.time.Duration.between(TimeUtil.now(), intent.getExpiresAt()).getSeconds();
        assertTrue(seconds > 9 * 60 && seconds <= 10 * 60, "صلاحية 10 دقائق: " + seconds);

        // بعد 9 دقائق (بقيت دقيقة) ما زالت تُكمَل
        intent.setExpiresAt(TimeUtil.now().plusMinutes(1));
        moyasarPayment("pay_v2", "paid", 40_250, prepared.get("givenId").asText());
        mvc.perform(postJson(PAY + "/mobile/final/confirm",
                        "{\"paymentAttemptId\":" + intent.getId() + ",\"paymentId\":\"pay_v2\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        assertTrue(request.isFinalPaid());
    }

    private RequestReport purchasing() {
        RequestReport v1 = sentReportWithTwoParts();
        decide(v1, a(v1), PartDecision.APPROVED);
        decide(v1, b(v1), PartDecision.REJECTED);
        payWithWallet();
        flow.sendToPurchasing(REQUEST_ID, technician, null);
        return v1;
    }

    private org.springframework.mock.web.MockMultipartFile pdf(String content) {
        return new org.springframework.mock.web.MockMultipartFile(
                "file", content + ".pdf", "application/pdf", content.getBytes());
    }

    private RequestReport sentReportWithTwoParts() {
        pricedAndBackToTechnician();
        reportService.createReport(REQUEST_ID, technician);
        reportService.sendLatestReport(REQUEST_ID, technician);
        return reports.get(reports.size() - 1);
    }

    private void pricedAndBackToTechnician() {
        addParts(part("Brake pads", 2, 50), part("Oil filter", 1, 20));
        sendToPricing();
        pricingService.startPricing(REQUEST_ID, pricer);
        price(working("Brake pads"), 150);
        price(working("Oil filter"), 80);
        pricingService.finishPricing(REQUEST_ID, pricer);
    }

    private void payWithWallet() {
        paymentService.payFinalWithWallet(REQUEST_ID, http);
    }

    private PartApprovalReportDto decide(RequestReport report, RequestPart part, PartDecision decision) {
        return approvalService.decide(REQUEST_ID, report.getId(), part.getId(), input(part, decision), customer);
    }

    private PartApprovalReportDto decideAll(RequestReport report, PartDecisionInputDto... inputs) {
        return approvalService.decideAll(REQUEST_ID, report.getId(), List.of(inputs), customer);
    }

    private PartDecisionInputDto input(RequestPart part, PartDecision decision) {
        PartDecisionInputDto dto = new PartDecisionInputDto();
        dto.setPartId(part.getId());
        dto.setDecision(decision);
        return dto;
    }

    private RequestPart a(RequestReport report) {
        return snapshot(report, "Brake pads");
    }

    private RequestPart b(RequestReport report) {
        return snapshot(report, "Oil filter");
    }

    private RequestPart snapshot(RequestReport report, String name) {
        return parts.stream().filter(p -> p.getReport() == report && name.equals(p.getName()))
                .findFirst().orElseThrow();
    }

    private RequestPart working(String name) {
        return parts.stream().filter(p -> p.getReport() == null && name.equals(p.getName()))
                .findFirst().orElseThrow();
    }

    private Integer sourceOf(RequestPart snapshot) {
        return RepairCycleService.paymentKey(snapshot);
    }

    private PartApprovalItemDto item(PartApprovalReportDto view, RequestPart part) {
        return view.getParts().stream().filter(p -> p.getPartId().equals(part.getId())).findFirst().orElseThrow();
    }

    private RequestApproval approvalOf(RequestReport report) {
        return approvals.stream().filter(a -> a.getReport() == report).findFirst().orElseThrow();
    }

    private RequestPartDecision decisionOf(RequestReport report, RequestPart part) {
        return decisions.stream().filter(d -> d.getReport() == report && d.getPart() == part)
                .findFirst().orElse(null);
    }

    private List<PaymentIntentPart> itemsOf(PaymentIntent intent) {
        return items.stream().filter(i -> i.getPaymentIntent() == intent).toList();
    }

    private ConfirmMobilePaymentRequest confirm(Integer attemptId, String paymentId) {
        ConfirmMobilePaymentRequest dto = new ConfirmMobilePaymentRequest();
        dto.setPaymentAttemptId(attemptId);
        dto.setPaymentId(paymentId);
        return dto;
    }

    private void moyasarPayment(String paymentId, String status, int amount, String givenId) {
        Map<String, Object> payment = new HashMap<>();
        payment.put("id", paymentId);
        payment.put("status", status);
        payment.put("amount", amount);
        payment.put("currency", "SAR");
        payment.put("metadata", Map.of("givenId", givenId));
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/payments/" + paymentId), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(payment));
    }

    private void moyasarInvoice(String invoiceId, String status, int amount, String paymentId) {
        Map<String, Object> invoice = new HashMap<>();
        invoice.put("id", invoiceId);
        invoice.put("status", status);
        invoice.put("amount", amount);
        invoice.put("currency", "SAR");
        if (paymentId != null) {
            invoice.put("payments", List.of(Map.of("id", paymentId, "status", "paid",
                    "amount", amount, "currency", "SAR")));
        }
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/invoices/" + invoiceId), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(invoice));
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
        PricingPartDto row = new PricingPartDto();
        row.setPartId(part.getId());
        row.setFinalPrice(unitPrice);
        PricingRequestDto dto = new PricingRequestDto();
        dto.setParts(List.of(row));
        pricingService.pricingRequest(REQUEST_ID, dto, pricer);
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

    private Optional<CarServiceRequest> requestById(Integer id) {
        if (id == REQUEST_ID) return Optional.of(request);
        if (id == OTHER_REQUEST_ID) return Optional.of(otherRequest);
        return Optional.empty();
    }

    private CarServiceRequest newRequest(int id, Customer owner) {
        CarServiceRequest r = new CarServiceRequest();
        r.setId(id);
        r.setOrderNumber("T-" + id);
        r.setCustomer(owner);
        r.setAssignedTechnician(technician);
        r.setStaffStatus(StaffRequestStatus.INSPECTION_IN_PROGRESS);
        r.setCustomerStatus(CustomerRequestStatus.CAR_INSPECTION);
        r.setPricingStatus(PricingStatus.NEW);
        // تاريخ ثابت قبل سياسة «الأجور لكل وحدة» (2026-12-10): المبالغ المتوقعة هنا بالأجور كما هي للسطر
        r.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 0));
        return r;
    }

    private Customer customer(int id) {
        User user = new User();
        user.setId(id);
        Customer c = new Customer();
        c.setId(id);
        c.setUser(user);
        user.setCustomer(c);
        return c;
    }

    private Employee employee(int id, EmployeeRole role) {
        User user = new User();
        user.setId(1000 + id);
        user.setFullName("Employee " + id);
        user.setRole(UserRole.EMPLOYEE);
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
        when(repo.existsByRequest_IdAndChangedAtAfterAndActionIn(anyInt(), any(), any())).thenAnswer(i -> {
            Collection<PartChangeAction> actions = i.getArgument(2);
            LocalDateTime after = i.getArgument(1);
            return partChanges.stream().anyMatch(c -> c.getRequest().getId().equals(i.getArgument(0))
                    && c.getChangedAt().isAfter(after) && actions.contains(c.getAction()));
        });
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
        when(repo.findById(anyInt())).thenAnswer(i -> reports.stream()
                .filter(r -> r.getId().equals(i.getArgument(0))).findFirst());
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

    private RequestPartDecisionRepository decisionRepository() {
        RequestPartDecisionRepository repo = mock(RequestPartDecisionRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            RequestPartDecision d = i.getArgument(0);
            if (d.getId() == null) {
                // محاكاة القيد الفريد (report_id, part_id)
                boolean exists = decisions.stream().anyMatch(x -> x.getReport() == d.getReport()
                        && x.getPart() == d.getPart());
                if (exists) throw new IllegalStateException("uk_part_decision_report_part");
                d.setId(ids.incrementAndGet());
                decisions.add(d);
            }
            return d;
        });
        when(repo.findByReport_Id(anyInt())).thenAnswer(i -> decisions.stream()
                .filter(d -> d.getReport().getId().equals(i.getArgument(0))).toList());
        when(repo.findByReport_IdAndPart_Id(anyInt(), anyInt())).thenAnswer(i -> decisions.stream()
                .filter(d -> d.getReport().getId().equals(i.getArgument(0))
                        && d.getPart().getId().equals(i.getArgument(1))).findFirst());
        return repo;
    }

    private PaymentIntentRepository intentRepository() {
        PaymentIntentRepository repo = mock(PaymentIntentRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            PaymentIntent p = i.getArgument(0);
            if (p.getId() == null) {
                p.setId(ids.incrementAndGet());
                intents.add(p);
            }
            return p;
        });
        when(repo.findById(anyInt())).thenAnswer(i -> intents.stream()
                .filter(p -> p.getId().equals(i.getArgument(0))).findFirst());
        when(repo.findByIdForUpdate(anyInt())).thenAnswer(i -> intents.stream()
                .filter(p -> p.getId().equals(i.getArgument(0))).findFirst());
        when(repo.findByInvoiceId(anyString())).thenAnswer(i -> intents.stream()
                .filter(p -> i.getArgument(0).equals(p.getInvoiceId())).findFirst());
        when(repo.findByGivenId(anyString())).thenAnswer(i -> intents.stream()
                .filter(p -> i.getArgument(0).equals(p.getGivenId())).findFirst());
        when(repo.findAllForRequest(anyInt())).thenAnswer(i -> intents.stream()
                .filter(p -> p.getReport() != null && p.getReport().getRequest().getId().equals(i.getArgument(0)))
                .toList());
        when(repo.findByReport_IdAndTypeOrderByCreatedAtDescIdDesc(anyInt(), any())).thenAnswer(i -> intents.stream()
                .filter(p -> p.getReport() != null && p.getReport().getId().equals(i.getArgument(0))
                        && p.getType() == i.getArgument(1))
                .sorted(Comparator.comparing(PaymentIntent::getId).reversed())
                .toList());
        return repo;
    }

    private PaymentIntentPartRepository itemRepository() {
        PaymentIntentPartRepository repo = mock(PaymentIntentPartRepository.class);
        org.mockito.stubbing.Answer<Object> save = i -> {
            PaymentIntentPart item = i.getArgument(0);
            // محاكاة القيد الفريد settled_part_id
            if (item.getSettledPartId() != null && items.stream().anyMatch(x -> x != item
                    && item.getSettledPartId().equals(x.getSettledPartId()))) {
                throw new IllegalStateException("uk_payment_part_settled");
            }
            if (item.getId() == null) {
                item.setId(ids.incrementAndGet());
                items.add(item);
            }
            return item;
        };
        when(repo.save(any())).thenAnswer(save);
        when(repo.saveAndFlush(any())).thenAnswer(save);
        when(repo.findByPaymentIntent_Id(anyInt())).thenAnswer(i -> items.stream()
                .filter(x -> x.getPaymentIntent().getId().equals(i.getArgument(0))).toList());
        when(repo.existsByPaymentIntent_Id(anyInt())).thenAnswer(i -> items.stream()
                .anyMatch(x -> x.getPaymentIntent().getId().equals(i.getArgument(0))));
        when(repo.findByRequest_IdOrderByCreatedAtAscIdAsc(anyInt())).thenAnswer(i -> items.stream()
                .filter(x -> x.getRequest().getId().equals(i.getArgument(0))).toList());
        when(repo.findByRequest_IdAndStatus(anyInt(), any())).thenAnswer(i -> items.stream()
                .filter(x -> x.getRequest().getId().equals(i.getArgument(0)) && x.getStatus() == i.getArgument(1))
                .toList());
        when(repo.findBySourcePartIdInAndStatus(any(), any())).thenAnswer(i -> {
            Collection<Integer> keys = i.getArgument(0);
            return items.stream().filter(x -> keys.contains(x.getSourcePartId()) && x.getStatus() == i.getArgument(1))
                    .toList();
        });
        when(repo.existsBySettledPartId(anyInt())).thenAnswer(i -> items.stream()
                .anyMatch(x -> i.getArgument(0).equals(x.getSettledPartId())));
        when(repo.existsByRequest_IdAndStatus(anyInt(), any())).thenAnswer(i -> items.stream()
                .anyMatch(x -> x.getRequest().getId().equals(i.getArgument(0)) && x.getStatus() == i.getArgument(1)));
        return repo;
    }
}
