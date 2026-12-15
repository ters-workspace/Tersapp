package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Enums.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * قرارات العميل لكل قطعة على إصدار التقرير المرسل، وعرض الحالات والملخص والسجل.
 * لا أسعار من الواجهة: كل المبالغ من نسخة القطع المجمّدة في التقرير.
 * رفض العميل لا ينهي الطلب ولا ينقله للتسليم (الاعتراضات في مرحلة تذاكر الدعم).
 */
@Service
@RequiredArgsConstructor
public class PartApprovalService {

    private static final List<PartChangeAction> CUSTOMER_LOG_ACTIONS =
            List.of(PartChangeAction.APPROVED, PartChangeAction.REJECTED, PartChangeAction.PAID);

    private final CarServiceRequestRepository requestRepo;
    private final RequestReportRepository reportRepo;
    private final RequestPartRepository partRepo;
    private final RequestApprovalRepository approvalRepo;
    private final RequestPartDecisionRepository decisionRepo;
    private final PaymentIntentPartRepository paymentItemRepo;
    private final PaymentIntentRepository paymentIntentRepo;
    private final RepairCycleService cycleService;
    private final PartPaymentService partPaymentService;
    private final PartsService partsService;
    private final NotificationService notificationService;
    private final SocketService socketService;
    private final RequestMapper requestMapper;

    // =========================================================
    // عرض التقرير بقطعه وحالاتها
    // =========================================================

    /** آخر إصدار مرئي للعميل مع حالة كل قطعة والملخص. */
    @Transactional(readOnly = true)
    public PartApprovalReportDto getCurrentReport(Integer requestId, Customer customer) {
        CarServiceRequest request = ownedRequest(requestId, customer, false);
        RequestReport report = cycleService.latestCustomerVisibleReport(requestId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        return toReportDto(request, report);
    }

    /** أي إصدار مرسل (للسجل)، للعميل المالك فقط. */
    @Transactional(readOnly = true)
    public PartApprovalReportDto getReport(Integer reportId, Customer customer) {
        RequestReport report = reportRepo.findById(reportId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        assertOwner(report.getRequest(), customer);
        if (!RepairCycleService.isVisibleToCustomer(report)) {
            throw new ApiException("التقرير غير موجود");
        }
        return toReportDto(report.getRequest(), report);
    }

    @Transactional(readOnly = true)
    public PartApprovalSummaryDto getSummary(Integer requestId, Customer customer) {
        return getCurrentReport(requestId, customer).getSummary();
    }

    // =========================================================
    // القرارات
    // =========================================================

    @Transactional
    public PartApprovalReportDto decide(Integer requestId, Integer reportId, Integer partId,
                                        PartDecisionInputDto input, Customer customer) {
        PartDecisionInputDto one = new PartDecisionInputDto();
        one.setPartId(partId);
        one.setDecision(input == null ? null : input.getDecision());
        one.setNote(input == null ? null : input.getNote());
        return decideAll(requestId, reportId, List.of(one), customer);
    }

    /** قرارات متعددة في معاملة واحدة (كلها أو لا شيء). */
    @Transactional
    public PartApprovalReportDto decideAll(Integer requestId, Integer reportId,
                                           List<PartDecisionInputDto> inputs, Customer customer) {
        if (inputs == null || inputs.isEmpty()) {
            throw new ApiException("يجب إرسال قرار واحد على الأقل");
        }
        Set<Integer> seen = new HashSet<>();
        for (PartDecisionInputDto input : inputs) {
            if (input.getPartId() == null || input.getDecision() == null) {
                throw new ApiException("رقم القطعة والقرار مطلوبان");
            }
            if (!seen.add(input.getPartId())) {
                throw new ApiException("قرارات متعارضة لنفس القطعة في نفس الطلب");
            }
        }

        CarServiceRequest request = ownedRequest(requestId, customer, true);
        RequestReport report = partPaymentService.currentDecidableReport(request);
        if (reportId != null && !report.getId().equals(reportId)) {
            throw new ApiException("هذا الإصدار ليس الإصدار الحالي للتقرير؛ حدّث الصفحة");
        }

        Map<Integer, PartPaymentService.PartState> states = partPaymentService.partStates(report).stream()
                .collect(Collectors.toMap(s -> s.part().getId(), Function.identity()));
        for (PartDecisionInputDto input : inputs) {
            PartPaymentService.PartState state = states.get(input.getPartId());
            if (state == null) {
                throw new ApiException("القطعة لا تتبع هذا التقرير");
            }
            applyDecision(request, report, state, input.getDecision(), trim(input.getNote()), customer);
        }

        partPaymentService.refreshReportApproval(report);
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);
        afterDecisions(request, report);
        return toReportDto(request, report);
    }

    /** المسار القديم "رفض التقرير": يرفض كل القطع غير المدفوعة وغير المقرَّرة دون إنهاء الطلب. */
    @Transactional
    public void rejectRemaining(Integer requestId, String note, Customer customer) {
        CarServiceRequest request = ownedRequest(requestId, customer, true);
        RequestReport report = partPaymentService.currentDecidableReport(request);
        List<PartPaymentService.PartState> states = partPaymentService.partStates(report);
        boolean any = false;
        for (PartPaymentService.PartState state : states) {
            if (state.payment() == PartPaymentStatus.UNPAID && state.decision() == null) {
                applyDecision(request, report, state, PartDecision.REJECTED, trim(note), customer);
                any = true;
            }
        }
        if (!any && !states.isEmpty()) {
            throw new ApiException("تمت معالجة التقرير مسبقاً");
        }
        approvalRepo.findByReport_Id(report.getId()).ifPresent(approval -> {
            approval.setCustomerNote(trim(note));
            approvalRepo.save(approval);
        });
        partPaymentService.refreshReportApproval(report);
        approvalRepo.findByReport_Id(report.getId()).ifPresent(approval -> {
            if (approval.getApproved() == null && states.isEmpty()) {
                approval.setApproved(false);
                approval.setDecisionAt(LocalDateTime.now());
                approvalRepo.save(approval);
            }
        });
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);
        afterDecisions(request, report);
    }

    /**
     * طلب تعديل من العميل (المسار القديم PUT /{id}/modify) على دورات التسعير والتقارير:
     * - قطعة غير مرسلة أو كميتها 0 → رفض لهذه القطعة.
     * - نفس الكمية → موافقة.
     * - كمية مختلفة → تبقى بلا قرار، ويُسجَّل طلب التعديل لموظف الصيانة الذي يعدّل قطع العمل
     *   ثم ينشئ إصدارًا جديدًا (CUSTOMER_MODIFICATION) ويرسله. العميل لا ينشئ إصدارات ولا يحدد أسعارًا.
     */
    @Transactional
    public void requestModification(Integer requestId, CustomerModifyReportDto dto, Customer customer) {
        if (dto == null || dto.getParts() == null) {
            throw new ApiException("يجب إرسال القطع");
        }
        CarServiceRequest request = ownedRequest(requestId, customer, true);
        RequestReport report = partPaymentService.currentDecidableReport(request);
        Map<Integer, Integer> wanted = new HashMap<>();
        for (CustomerPartDto p : dto.getParts()) {
            if (p.getPartId() == null) {
                throw new ApiException("رقم القطعة مطلوب");
            }
            wanted.put(p.getPartId(), p.getQuantity());
        }

        List<PartPaymentService.PartState> states = partPaymentService.partStates(report);
        Set<Integer> reportPartIds = states.stream().map(s -> s.part().getId()).collect(Collectors.toSet());
        if (!reportPartIds.containsAll(wanted.keySet())) {
            throw new ApiException("القطعة لا تتبع هذا التقرير");
        }

        List<String> changes = new ArrayList<>();
        for (PartPaymentService.PartState state : states) {
            RequestPart part = state.part();
            Integer quantity = wanted.get(part.getId());
            if (state.payment() != PartPaymentStatus.UNPAID) {
                if (quantity != null && !quantity.equals(part.getQuantity())) {
                    throw new ApiException("لا يمكن تعديل القطعة \"" + part.getName() + "\" بعد بدء دفعها أو سدادها");
                }
                continue;
            }
            if (quantity == null || quantity <= 0) {
                applyDecision(request, report, state, PartDecision.REJECTED, "طلب العميل حذف القطعة", customer);
            } else if (quantity.equals(part.getQuantity())) {
                applyDecision(request, report, state, PartDecision.APPROVED, null, customer);
            } else {
                changes.add("#" + part.getId() + " " + part.getName() + ": " + part.getQuantity() + " → " + quantity);
            }
        }

        RequestApproval approval = approvalRepo.findByReport_Id(report.getId())
                .orElseThrow(() -> new ApiException("لا يوجد سجل موافقة للتقرير"));
        if (!changes.isEmpty()) {
            String note = "طلب تعديل الكمية: " + String.join("، ", changes);
            approval.setCustomerNote(note.length() > 500 ? note.substring(0, 500) : note);
            approval.setModificationRequestedAt(LocalDateTime.now());
            approvalRepo.save(approval);
        }
        partPaymentService.refreshReportApproval(report);
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);

        if (!changes.isEmpty() && request.getAssignedTechnician() != null
                && request.getAssignedTechnician().getUser() != null) {
            notificationService.sendForRequest(
                    request.getAssignedTechnician().getUser(),
                    NotificationType.QUOTATION_UPDATED,
                    NotificationCategory.QUOTATION,
                    request,
                    "طلب تعديل على التقرير",
                    "طلب العميل تعديل كميات في تقرير الطلب #" + request.getOrderNumber()
                            + "؛ عدّل القطع ثم أنشئ إصدارًا جديدًا وأرسله.",
                    "Report change requested",
                    "The customer requested quantity changes in the report of request #"
                            + request.getOrderNumber() + "; update the parts, then create and send a new version.",
                    "REPORT_CHANGE_REQUESTED:" + report.getId()
            );
        }
        afterDecisions(request, report);
    }

    // =========================================================
    // السجل
    // =========================================================

    @Transactional(readOnly = true)
    public CustomerApprovalHistoryDto getHistory(Integer requestId, Customer customer) {
        CarServiceRequest request = ownedRequest(requestId, customer, false);
        CustomerApprovalHistoryDto dto = new CustomerApprovalHistoryDto();
        dto.setRequestId(requestId);
        dto.setReports(reportRepo.findByRequest_IdOrderByCreatedAtAsc(requestId).stream()
                .filter(RepairCycleService::isVisibleToCustomer)
                .map(report -> toReportDto(request, report))
                .toList());
        dto.setDecisionLog(cycleService.partHistory(requestId).stream()
                .filter(change -> CUSTOMER_LOG_ACTIONS.contains(change.getAction()))
                .map(change -> {
                    PartDecisionHistoryDto row = new PartDecisionHistoryDto();
                    row.setPartId(change.getPartId());
                    row.setAction(change.getAction());
                    row.setOldValue(change.getOldValue());
                    row.setNewValue(change.getNewValue());
                    row.setPricingCycleNumber(change.getPricingCycle() == null
                            ? null : change.getPricingCycle().getCycleNumber());
                    row.setAt(change.getChangedAt());
                    return row;
                })
                .toList());
        dto.setPayments(paymentHistory(requestId));
        return dto;
    }

    public List<PartPaymentHistoryDto> paymentHistory(Integer requestId) {
        List<PaymentIntentPart> allItems = paymentItemRepo.findByRequest_IdOrderByCreatedAtAscIdAsc(requestId);
        Map<Integer, List<PaymentIntentPart>> items = allItems.stream()
                .filter(i -> i.getPaymentIntent() != null)
                .collect(Collectors.groupingBy(i -> i.getPaymentIntent().getId()));
        List<PartPaymentHistoryDto> rows = new ArrayList<>(paymentIntentRepo.findAllForRequest(requestId).stream()
                .filter(intent -> intent.getType() == PaymentIntentType.FINAL_PAYMENT)
                .map(intent -> {
                    PartPaymentHistoryDto row = new PartPaymentHistoryDto();
                    row.setPaymentIntentId(intent.getId());
                    row.setStatus(intent.getPaymentStatus());
                    row.setMethod(intent.getPaymentMethod());
                    RequestReport report = intent.getReport();
                    if (report != null) {
                        row.setReportId(report.getId());
                        row.setReportVersion(report.getVersion());
                        row.setPricingCycleNumber(report.getPricingCycle() == null
                                ? null : report.getPricingCycle().getCycleNumber());
                    }
                    row.setAmount(intent.getInitialPaymentAmount());
                    row.setCouponDiscount(intent.getDiscount());
                    row.setCreatedAt(intent.getCreatedAt());
                    row.setPaidAt(intent.getPaidAt());
                    List<PaymentIntentPart> own = items.getOrDefault(intent.getId(), List.of());
                    row.setLegacyFullReportPayment(own.stream()
                            .noneMatch(i -> i.getPart() != null && i.getPart().getReport() != null));
                    row.setParts(own.stream().map(PartApprovalService::historyItem).toList());
                    return row;
                })
                .toList());

        // سداد قديم من المحفظة بلا محاولة دفع (مُرحَّل بـ database/04d): صف لكل حركة محفظة
        allItems.stream()
                .filter(i -> i.getPaymentIntent() == null && i.getWalletTransaction() != null)
                .collect(Collectors.groupingBy(i -> i.getWalletTransaction().getId(),
                        LinkedHashMap::new, Collectors.toList()))
                .forEach((txId, own) -> {
                    WalletTransaction tx = own.get(0).getWalletTransaction();
                    PartPaymentHistoryDto row = new PartPaymentHistoryDto();
                    row.setStatus(PaymentStatus.PAID);
                    row.setMethod(PaymentMethod.WALLET);
                    RequestReport report = own.get(0).getReport();
                    if (report != null) {
                        row.setReportId(report.getId());
                        row.setReportVersion(report.getVersion());
                    }
                    // مبلغ حركة المحفظة مخزن بالهللة
                    row.setAmount(tx.getAmount() == null ? null : tx.getAmount() / 100.0);
                    row.setCreatedAt(tx.getCreatedAt());
                    row.setPaidAt(tx.getCreatedAt());
                    row.setLegacyFullReportPayment(true);
                    row.setParts(own.stream().map(PartApprovalService::historyItem).toList());
                    rows.add(row);
                });
        return rows;
    }

    private static PartPaymentHistoryDto.Item historyItem(PaymentIntentPart i) {
        PartPaymentHistoryDto.Item item = new PartPaymentHistoryDto.Item();
        item.setPartId(i.getPart() == null ? null : i.getPart().getId());
        item.setSourcePartId(i.getSourcePartId());
        item.setName(i.getPart() == null ? null : i.getPart().getName());
        item.setLineAmount(i.getLineAmount());
        item.setStatus(i.getStatus());
        return item;
    }

    // =========================================================
    // موظف الصيانة: القطع المعتمدة والمدفوعة
    // =========================================================

    @Transactional(readOnly = true)
    public List<TechnicianPartStatusDto> getTechnicianPartStatuses(Integer requestId, Employee technician) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        partsService.validateTechnician(request, technician);

        // آخر حالة لكل هوية قطعة من الإصدارات المرسلة (الأحدث يغلب)
        Map<Integer, PartPaymentService.PartState> latestByKey = new HashMap<>();
        Map<Integer, Integer> versionByKey = new HashMap<>();
        for (RequestReport report : reportRepo.findByRequest_IdOrderByCreatedAtAsc(requestId)) {
            if (!RepairCycleService.isVisibleToCustomer(report)) {
                continue;
            }
            for (PartPaymentService.PartState state : partPaymentService.partStates(report)) {
                latestByKey.put(state.key(), state);
                versionByKey.put(state.key(), report.getVersion());
            }
        }

        List<TechnicianPartStatusDto> rows = new ArrayList<>();
        for (RequestPart part : cycleService.workingParts(requestId)) {
            PartPaymentService.PartState state = latestByKey.get(part.getId());
            boolean paid = cycleService.isPartPaid(part);
            boolean inProgress = !paid && cycleService.isPartPaymentInProgress(part);
            TechnicianPartStatusDto row = new TechnicianPartStatusDto();
            row.setPartId(part.getId());
            row.setName(part.getName());
            row.setType(part.getType());
            row.setQuantity(part.getQuantity());
            row.setUnitPrice(part.getFinalPrice());
            row.setLaborCost(part.getLaborCost());
            row.setLastReportVersion(versionByKey.get(part.getId()));
            row.setDecision(state == null ? (paid ? PartDecision.APPROVED : null) : state.decision());
            row.setPaymentStatus(paid ? PartPaymentStatus.PAID
                    : inProgress ? PartPaymentStatus.PAYMENT_IN_PROGRESS : PartPaymentStatus.UNPAID);
            row.setPaidAt(state == null ? null : state.paidAt());
            row.setLocked(paid || inProgress);
            row.setReadyForRepair(paid);
            rows.add(row);
        }
        return rows;
    }

    // =========================================================
    // مساعدات
    // =========================================================

    private void applyDecision(CarServiceRequest request,
                               RequestReport report,
                               PartPaymentService.PartState state,
                               PartDecision decision,
                               String note,
                               Customer customer) {
        RequestPart part = state.part();
        if (state.payment() == PartPaymentStatus.PAID) {
            throw new ApiException("القطعة \"" + part.getName() + "\" مدفوعة؛ لا يمكن تغيير قرارها");
        }
        if (state.payment() == PartPaymentStatus.PAYMENT_IN_PROGRESS) {
            throw new ApiException("القطعة \"" + part.getName()
                    + "\" ضمن عملية دفع قائمة؛ لا يمكن تغيير قرارها الآن");
        }
        RequestPartDecision row = state.decisionRow();
        PartDecision old = row == null ? null : row.getDecision();
        if (row != null && old == decision && Objects.equals(row.getNote(), note)) {
            return; // نفس القرار: لا تكرار
        }
        LocalDateTime now = LocalDateTime.now();
        if (row == null) {
            row = new RequestPartDecision();
            row.setRequest(request);
            row.setReport(report);
            row.setPart(part);
            row.setSourcePartId(part.getSourcePartId());
            row.setPricingCycle(report.getPricingCycle());
            row.setCustomer(customer);
            row.setDecidedAt(now);
        } else {
            row.setUpdatedAt(now);
            row.setDecidedAt(now);
        }
        row.setDecision(decision);
        row.setNote(note);
        decisionRepo.save(row);

        cycleService.recordPartChange(request, part.getId(),
                decision == PartDecision.APPROVED ? PartChangeAction.APPROVED : PartChangeAction.REJECTED,
                customer.getId(), "CUSTOMER",
                "decision=" + (old == null ? "PENDING" : old.name()),
                "decision=" + decision.name() + "; reportId=" + report.getId()
                        + "; version=" + report.getVersion()
                        + "; sourcePartId=" + part.getSourcePartId()
                        + (note == null ? "" : "; note=" + note));
    }

    private void afterDecisions(CarServiceRequest request, RequestReport report) {
        socketService.send("/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request));
        notifyPricingIfReportRejected(request, report);
        List<PartPaymentService.PartState> states = partPaymentService.partStates(report);
        boolean allDecided = !states.isEmpty() && states.stream().allMatch(s -> s.decision() != null);
        if (allDecided && states.stream().anyMatch(s -> s.decision() == PartDecision.APPROVED)) {
            // «على بركة الله!»: تأكيد للعميل عند اكتمال قراره بموافقة على قطعة واحدة على الأقل
            notificationService.notifyRequestCustomer(request, NotificationTemplate.OFFER_APPROVED, null,
                    "OFFER_APPROVED:" + report.getId());
        }
        if (allDecided && request.getAssignedTechnician() != null
                && request.getAssignedTechnician().getUser() != null) {
            long approved = states.stream().filter(s -> s.decision() == PartDecision.APPROVED).count();
            notificationService.sendForRequest(
                    request.getAssignedTechnician().getUser(),
                    NotificationType.QUOTATION_UPDATED,
                    NotificationCategory.QUOTATION,
                    request,
                    "قرار العميل على التقرير",
                    "قرّر العميل على كل قطع التقرير للطلب #" + request.getOrderNumber()
                            + ": " + approved + " معتمدة، " + (states.size() - approved) + " مرفوضة.",
                    "Customer decision on the report",
                    "The customer decided on all report parts for request #" + request.getOrderNumber()
                            + ": " + approved + " approved, " + (states.size() - approved) + " rejected.",
                    "REPORT_DECIDED:" + report.getId()
            );
        }
    }

    /** رفض العميل تقرير التسعير (كل القطع): تنبيه لموظف التسعير، ويظهر له Tag «تم رفض التقرير». */
    private void notifyPricingIfReportRejected(CarServiceRequest request, RequestReport report) {
        boolean rejected = approvalRepo.findByReport_Id(report.getId())
                .map(approval -> Boolean.FALSE.equals(approval.getApproved()))
                .orElse(false);
        Employee pricing = report.getPricingCycle() != null && report.getPricingCycle().getPricingEmployee() != null
                ? report.getPricingCycle().getPricingEmployee()
                : request.getAssignedPricingEmployee();
        if (!rejected || pricing == null || pricing.getUser() == null) {
            return;
        }
        notificationService.sendForRequest(
                pricing.getUser(),
                NotificationType.QUOTATION_UPDATED,
                NotificationCategory.QUOTATION,
                request,
                "تم رفض التقرير",
                "رفض العميل تقرير التسعير (الإصدار " + report.getVersion() + ") للطلب #"
                        + request.getOrderNumber() + ".",
                "Report rejected",
                "The customer rejected the pricing report (version " + report.getVersion()
                        + ") for request #" + request.getOrderNumber() + ".",
                "REPORT_REJECTED_PRICING:" + report.getId()
        );
    }

    public PartApprovalReportDto toReportDto(CarServiceRequest request, RequestReport report) {
        List<PartPaymentService.PartState> states = partPaymentService.partStates(report);
        boolean current = isCurrent(request, report);

        PartApprovalReportDto dto = new PartApprovalReportDto();
        dto.setRequestId(request.getId());
        dto.setOrderNumber(request.getOrderNumber());
        dto.setReportId(report.getId());
        dto.setReportNumber(report.getReportNumber());
        dto.setVersion(report.getVersion());
        dto.setVersionType(report.getVersionType());
        dto.setPricingCycleNumber(report.getPricingCycle() == null ? null : report.getPricingCycle().getCycleNumber());
        dto.setSentAt(report.getSentAt());
        dto.setParts(states.stream().map(s -> toItem(s, current)).toList());
        dto.setSummary(summary(request, report, states, current));
        return dto;
    }

    public static PartApprovalItemDto toItem(PartPaymentService.PartState s, boolean current) {
        RequestPart part = s.part();
        PartApprovalItemDto item = new PartApprovalItemDto();
        item.setPartId(part.getId());
        item.setSourcePartId(s.key());
        item.setName(part.getName());
        item.setType(part.getType());
        item.setQuantity(part.getQuantity());
        item.setUnitPrice(part.getFinalPrice());
        item.setLaborCost(part.getLaborCost());
        item.setTotal(RepairCycleService.lineAmount(part));
        item.setDecision(s.decision());
        item.setDecidedAt(s.decisionRow() == null ? null : s.decisionRow().getDecidedAt());
        item.setDecisionNote(s.decisionRow() == null ? null : s.decisionRow().getNote());
        item.setDecisionCarriedFromPayment(s.carriedFromPayment());
        item.setPaymentStatus(s.payment());
        item.setPaidAt(s.paidAt());
        boolean changeable = current && s.payment() == PartPaymentStatus.UNPAID;
        item.setDecisionRequired(changeable && s.decision() == null);
        item.setCanChangeDecision(changeable);
        item.setReadyForRepair(s.decision() == PartDecision.APPROVED && s.payment() == PartPaymentStatus.PAID);
        return item;
    }

    private PartApprovalSummaryDto summary(CarServiceRequest request, RequestReport report,
                                           List<PartPaymentService.PartState> states, boolean current) {
        PartApprovalSummaryDto dto = new PartApprovalSummaryDto();
        dto.setRequestId(request.getId());
        dto.setReportId(report.getId());
        dto.setReportVersion(report.getVersion());
        dto.setPricingCycleNumber(report.getPricingCycle() == null ? null : report.getPricingCycle().getCycleNumber());
        dto.setCurrentReport(current);
        dto.setDecisionStatus(PartPaymentService.decisionStatus(states));
        dto.setTotalParts(states.size());
        dto.setApprovedCount((int) states.stream().filter(s -> s.decision() == PartDecision.APPROVED).count());
        dto.setRejectedCount((int) states.stream().filter(s -> s.decision() == PartDecision.REJECTED).count());
        dto.setPendingCount((int) states.stream().filter(s -> s.decision() == null).count());
        dto.setPaidCount((int) states.stream().filter(s -> s.payment() == PartPaymentStatus.PAID).count());
        dto.setPaymentInProgressCount((int) states.stream()
                .filter(s -> s.payment() == PartPaymentStatus.PAYMENT_IN_PROGRESS).count());
        List<RequestPart> due = states.stream()
                .filter(s -> s.decision() == PartDecision.APPROVED && s.payment() != PartPaymentStatus.PAID)
                .map(PartPaymentService.PartState::part)
                .toList();
        dto.setApprovedUnpaidCount(due.size());
        PartPaymentService.GroupAmount amount = current && !due.isEmpty()
                ? partPaymentService.groupAmount(request, due)
                : new PartPaymentService.GroupAmount(0, 0, 0, 0);
        dto.setDueSubtotal(amount.subtotal());
        dto.setDueDiscount(amount.discount());
        dto.setDueVat(amount.vat());
        dto.setAmountDue(amount.total());
        dto.setPaidTotal(RepairCycleService.round(partPaymentService.paidTotal(request.getId())));
        dto.setReadyForRepair(PartPaymentService.readyForRepair(states));
        return dto;
    }

    /** الإصدار الحالي القابل للقرار (دون رمي أخطاء). */
    private boolean isCurrent(CarServiceRequest request, RequestReport report) {
        try {
            return partPaymentService.currentDecidableReport(request).getId().equals(report.getId());
        } catch (ApiException e) {
            return false;
        }
    }

    private CarServiceRequest ownedRequest(Integer requestId, Customer customer, boolean lock) {
        CarServiceRequest request = (lock ? requestRepo.findByIdForUpdate(requestId) : requestRepo.findById(requestId))
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        assertOwner(request, customer);
        return request;
    }

    private static void assertOwner(CarServiceRequest request, Customer customer) {
        if (request == null || request.getCustomer() == null || customer == null
                || !request.getCustomer().getId().equals(customer.getId())) {
            throw new ApiException("غير مصرح لك", 403);
        }
    }

    private static String trim(String value) {
        if (value == null || value.isBlank()) return null;
        String t = value.trim();
        return t.length() > 500 ? t.substring(0, 500) : t;
    }
}
