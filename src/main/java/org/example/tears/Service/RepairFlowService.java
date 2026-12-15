package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.InvoiceDto;
import org.example.tears.DTO.PurchasePartDto;
import org.example.tears.DTO.PurchaseTaskDto;
import org.example.tears.DTO.RequestCyclesDto;
import org.example.tears.Enums.*;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * مراحل ما بعد موافقة العميل ودفعه، ودورات الطلب:
 * - الشراء: موظف الصيانة يرسل القطع المعتمدة والمدفوعة لموظف التسعير (REPORT_WRITING → PURCHASING)،
 *   وموظف التسعير لا يُنهي الشراء إلا بعد فاتورة شراء واحدة على الأقل، فيعود الطلب لموظف الصيانة
 *   مع بقاء الحالة PURCHASING حتى يبدأ الإصلاح.
 * - الإصلاح: كل دخول إلى REPAIRING يفتح دورة إصلاح، ولا يُسمح بالانتقال إلى TESTING إلا بفاتورة
 *   إصلاح لهذه الدورة. الطلبات التي كانت في REPAIRING قبل هذه الميزة (بلا دورة مفتوحة) مستثناة.
 * - الفحص: الرجوع من TESTING إلى INSPECTION_IN_PROGRESS يفتح دورة فحص جديدة.
 * لا يُحذف أو يُستبدل أي سجل سابق (قطع، تقارير، قرارات، مدفوعات، فواتير).
 */
@Service
@RequiredArgsConstructor
public class RepairFlowService {

    public static final String PURCHASE_REQUIRED_MESSAGE =
            "يجب إرسال القطع المعتمدة والمدفوعة لموظف التسعير للشراء قبل بدء الإصلاح";
    public static final String REPAIR_INVOICE_REQUIRED_MESSAGE =
            "لا يمكن الانتقال إلى «قيد التجربة» قبل إرفاق فاتورة الإصلاح";
    public static final String PURCHASE_INVOICE_REQUIRED_MESSAGE =
            "لا يمكن إنهاء الشراء قبل إرفاق فاتورة شراء واحدة على الأقل";
    public static final String DUPLICATE_PURCHASE_INVOICE_MESSAGE =
            "هذه الفاتورة مرفقة مسبقًا لنفس مهمة الشراء";
    public static final String DUPLICATE_REPAIR_INVOICE_MESSAGE =
            "هذه الفاتورة مرفقة مسبقًا لنفس دورة الإصلاح";

    private final CarServiceRequestRepository requestRepo;
    private final RequestReportRepository reportRepo;
    private final PricingCycleRepository pricingCycleRepo;
    private final PurchaseTaskRepository purchaseRepo;
    private final RepairCycleRepository repairCycleRepo;
    private final InspectionCycleRepository inspectionCycleRepo;
    private final RequestInvoiceRepository invoiceRepo;
    private final RequestStatusHistoryRepository historyRepo;
    private final PartPaymentService partPaymentService;
    private final RepairCycleService cycleService;
    private final InvoiceFileStorage storage;
    private final InvoiceAccessPolicy accessPolicy;
    private final NotificationService notificationService;

    // =========================================================
    // الشراء
    // =========================================================

    /** القطع التي دخلت الشراء في هذا التقرير: معتمدة ومدفوعة في هذا الإصدار (لا المنقولة من دفع سابق). */
    public List<PartPaymentService.PartState> purchasableParts(RequestReport report) {
        return partPaymentService.partStates(report).stream()
                .filter(s -> s.decision() == PartDecision.APPROVED)
                .filter(s -> s.payment() == PartPaymentStatus.PAID)
                .filter(s -> !s.carriedFromPayment())
                .toList();
    }

    /** هل يحتاج التقرير المعتمد إلى مرحلة شراء قبل الإصلاح؟ */
    public boolean needsPurchase(RequestReport report) {
        return !purchaseRepo.existsByReport_Id(report.getId()) && !purchasableParts(report).isEmpty();
    }

    @Transactional
    public PurchaseTaskDto sendToPurchasing(Integer requestId, Employee technician, String note) {
        CarServiceRequest request = lockRequest(requestId);
        validateTechnician(request, technician);

        if (request.getStaffStatus() == StaffRequestStatus.PURCHASING) {
            throw new ApiException("أُرسلت القطع للشراء مسبقًا");
        }
        if (request.getStaffStatus() != StaffRequestStatus.REPORT_WRITING) {
            throw new ApiException("لا يمكن إرسال القطع للشراء في هذه المرحلة");
        }
        RequestReport report = reportRepo.findByRequest_IdAndLatestTrue(requestId)
                .orElseThrow(() -> new ApiException("لا يوجد تقرير تسعير"));
        if (!report.isSent()) {
            throw new ApiException("لم يُرسل تقرير التسعير للعميل بعد");
        }
        if (cycleService.partsChangedSince(requestId, report.getCreatedAt())) {
            throw new ApiException("عُدّلت القطع بعد إصدار التقرير؛ لا يمكن إرسالها للشراء");
        }
        if (purchaseRepo.existsByReport_Id(report.getId())) {
            throw new ApiException("أُرسلت قطع هذا التقرير للشراء مسبقًا");
        }
        List<PartPaymentService.PartState> states = partPaymentService.partStates(report);
        if (!PartPaymentService.readyForRepair(states)) {
            throw new ApiException(
                    "لا يمكن إرسال القطع للشراء قبل أن يقرر العميل كل القطع ويسدد القطع المعتمدة");
        }
        if (purchasableParts(report).isEmpty()) {
            throw new ApiException("لا توجد قطع معتمدة ومدفوعة في هذا التقرير تحتاج إلى شراء");
        }

        Employee pricingEmployee = report.getPricingCycle() != null
                && report.getPricingCycle().getPricingEmployee() != null
                ? report.getPricingCycle().getPricingEmployee()
                : request.getAssignedPricingEmployee();
        if (pricingEmployee == null || pricingEmployee.getEmployeeRole() != EmployeeRole.PRICING) {
            throw new ApiException("لا يوجد موظف تسعير مرتبط بهذا التقرير لاستكمال الشراء");
        }

        LocalDateTime now = LocalDateTime.now();
        PurchaseTask task = new PurchaseTask();
        task.setRequest(request);
        task.setReport(report);
        task.setPricingCycle(report.getPricingCycle());
        task.setTechnician(technician);
        task.setPricingEmployee(pricingEmployee);
        task.setSentAt(now);
        task.setNote(trim(note));
        purchaseRepo.save(task);

        StaffRequestStatus previous = request.getStaffStatus();
        request.setStaffStatus(StaffRequestStatus.PURCHASING);
        request.setCustomerStatus(CustomerRequestStatus.UNDER_REPAIR);
        request.setPricingStatus(PricingStatus.PURCHASING);
        request.setAssignedPricingEmployee(pricingEmployee);
        request.setCurrentEmployee(pricingEmployee);
        request.setLastUpdated(now);
        requestRepo.save(request);
        saveHistory(request, technician.getId(), previous);

        notify(pricingEmployee, NotificationType.REQUEST_ASSIGNED,
                "مهمة شراء قطع جديدة",
                "أرسل موظف الصيانة القطع المعتمدة والمدفوعة للطلب #" + request.getOrderNumber()
                        + " لاستكمال الشراء. أرفق فاتورة الشراء قبل إنهاء المهمة.",
                "New parts purchase task",
                "The maintenance employee sent the approved and paid parts of request #"
                        + request.getOrderNumber()
                        + " to complete the purchase. Attach the purchase invoice before finishing the task.",
                request, "PURCHASE_TASK:" + request.getId() + ":" + report.getId());
        return toDto(task, null);
    }

    @Transactional(readOnly = true)
    public PurchaseTaskDto getCurrentPurchase(Integer requestId, User user) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        PurchaseTask task = purchaseRepo.findTopByRequest_IdOrderBySentAtDescIdDesc(requestId)
                .orElseThrow(() -> new ApiException("لا توجد مهمة شراء لهذا الطلب"));
        assertCanViewPurchase(request, task, user);
        return toDto(task, user);
    }

    @Transactional
    public InvoiceDto uploadPurchaseInvoice(Integer requestId, MultipartFile file, String note,
                                            Employee pricingEmployee) {
        CarServiceRequest request = lockRequest(requestId);
        PurchaseTask task = openPurchaseTaskFor(request, pricingEmployee);

        InvoiceFileStorage.Checked checked = storage.check(file);
        if (invoiceRepo.existsByPurchaseTask_IdAndContentSha256(task.getId(), checked.sha256())) {
            throw new ApiException(DUPLICATE_PURCHASE_INVOICE_MESSAGE, 409);
        }
        RequestInvoice invoice = newInvoice(request, InvoiceType.PURCHASE, pricingEmployee, note,
                storage.store(checked, request.getId(), originalName(file)));
        invoice.setPurchaseTask(task);
        invoice.setReport(task.getReport());
        persistInvoice(invoice, DUPLICATE_PURCHASE_INVOICE_MESSAGE);
        return toInvoiceDto(invoice);
    }

    @Transactional
    public PurchaseTaskDto completePurchase(Integer requestId, Employee pricingEmployee) {
        CarServiceRequest request = lockRequest(requestId);
        PurchaseTask task = openPurchaseTaskFor(request, pricingEmployee);
        if (!invoiceRepo.existsByPurchaseTask_IdAndType(task.getId(), InvoiceType.PURCHASE)) {
            throw new ApiException(PURCHASE_INVOICE_REQUIRED_MESSAGE);
        }
        LocalDateTime now = LocalDateTime.now();
        task.setCompletedAt(now);
        task.setCompletedBy(pricingEmployee);
        purchaseRepo.save(task);

        // يعود الطلب لموظف الصيانة مع بقاء حالة الطلب «جاري شراء القطع» حتى يبدأ الإصلاح
        request.setPricingStatus(PricingStatus.PRICED);
        request.setCurrentEmployee(request.getAssignedTechnician());
        request.setLastUpdated(now);
        requestRepo.save(request);
        saveHistory(request, pricingEmployee.getId(), request.getStaffStatus());

        notify(request.getAssignedTechnician(), NotificationType.REQUEST_STATUS_CHANGED,
                "اكتمل شراء القطع",
                "أنهى موظف التسعير شراء قطع الطلب #" + request.getOrderNumber()
                        + "، ويمكنك الآن بدء الإصلاح.",
                "Parts purchase completed",
                "The pricing employee finished purchasing the parts of request #" + request.getOrderNumber()
                        + ". You can now start the repair.",
                request, "PURCHASE_DONE:" + task.getId());
        return toDto(task, null);
    }

    private PurchaseTask openPurchaseTaskFor(CarServiceRequest request, Employee pricingEmployee) {
        if (pricingEmployee == null || pricingEmployee.getEmployeeRole() != EmployeeRole.PRICING) {
            throw new ApiException("هذه العملية خاصة بموظف التسعير", 403);
        }
        if (request.getStaffStatus() != StaffRequestStatus.PURCHASING) {
            throw new ApiException("الطلب ليس في مرحلة شراء القطع");
        }
        PurchaseTask task = purchaseRepo.findTopByRequest_IdOrderBySentAtDescIdDesc(request.getId())
                .orElseThrow(() -> new ApiException("لا توجد مهمة شراء لهذا الطلب"));
        if (task.getPricingEmployee() == null
                || !Objects.equals(task.getPricingEmployee().getId(), pricingEmployee.getId())) {
            throw new ApiException("مهمة الشراء غير مسندة إليك", 403);
        }
        if (task.isCompleted()) {
            throw new ApiException("اكتملت مهمة الشراء مسبقًا");
        }
        return task;
    }

    private void assertCanViewPurchase(CarServiceRequest request, PurchaseTask task, User user) {
        if (user == null) {
            throw new ApiException("غير مصرح لك", 403);
        }
        if (user.getRole() == UserRole.ADMIN) {
            return;
        }
        Employee employee = user.getEmployee();
        if (employee != null && (sameEmployee(employee, request.getAssignedTechnician())
                || sameEmployee(employee, task.getPricingEmployee()))) {
            return;
        }
        throw new ApiException("غير مصرح لك", 403);
    }

    // =========================================================
    // الانتقالات (تُستدعى من RequestWorkflowService و PartsService)
    // =========================================================

    /** REPORT_WRITING → REPAIRING مباشرة مسموح فقط إن لم يكن في التقرير قطع جديدة تحتاج شراء. */
    public void assertNoPendingPurchase(RequestReport report) {
        if (needsPurchase(report)) {
            throw new ApiException(PURCHASE_REQUIRED_MESSAGE);
        }
    }

    /** PURCHASING → REPAIRING: يجب أن تكون مهمة الشراء الحالية مكتملة (بفاتورة). */
    public PurchaseTask assertPurchaseCompleted(Integer requestId) {
        PurchaseTask task = purchaseRepo.findTopByRequest_IdOrderBySentAtDescIdDesc(requestId)
                .orElseThrow(() -> new ApiException("لا توجد مهمة شراء لهذا الطلب"));
        if (!task.isCompleted()) {
            throw new ApiException("لا يمكن بدء الإصلاح قبل أن يُنهي موظف التسعير الشراء ويرفق فاتورة الشراء");
        }
        return task;
    }

    /** يُستدعى بعد دخول الطلب إلى REPAIRING: يفتح دورة إصلاح جديدة مرتبطة بالتقرير ومهمة الشراء. */
    public RepairCycle startRepairCycle(CarServiceRequest request, Employee technician) {
        LocalDateTime now = LocalDateTime.now();
        repairCycleRepo.findTopByRequest_IdAndEndedAtIsNullOrderByCycleNumberDesc(request.getId())
                .ifPresent(open -> {
                    open.setEndedAt(now);
                    open.setEndReason(RepairCycleEndReason.NEW_PARTS);
                    repairCycleRepo.save(open);
                });
        RequestReport report = reportRepo.findByRequest_IdAndLatestTrue(request.getId()).orElse(null);
        RepairCycle cycle = new RepairCycle();
        cycle.setRequest(request);
        cycle.setCycleNumber(repairCycleRepo.findTopByRequest_IdOrderByCycleNumberDesc(request.getId())
                .map(c -> c.getCycleNumber() + 1).orElse(1));
        cycle.setReport(report);
        cycle.setPurchaseTask(report == null ? null : purchaseRepo.findByReport_Id(report.getId()).orElse(null));
        cycle.setTechnician(technician);
        cycle.setStartedAt(now);
        return repairCycleRepo.save(cycle);
    }

    /**
     * REPAIRING → TESTING: فاتورة إصلاح للدورة المفتوحة شرط، ثم تُغلق الدورة.
     * طلب دخل REPAIRING قبل هذه الميزة (لا دورة مفتوحة) مستثنى.
     */
    public void finishRepairCycleForTesting(Integer requestId) {
        RepairCycle open = repairCycleRepo
                .findTopByRequest_IdAndEndedAtIsNullOrderByCycleNumberDesc(requestId).orElse(null);
        if (open == null) {
            return;
        }
        if (!invoiceRepo.existsByRepairCycle_IdAndType(open.getId(), InvoiceType.REPAIR)) {
            throw new ApiException(REPAIR_INVOICE_REQUIRED_MESSAGE);
        }
        open.setEndedAt(LocalDateTime.now());
        open.setEndReason(RepairCycleEndReason.MOVED_TO_TESTING);
        repairCycleRepo.save(open);
    }

    /** REPAIRING → PARTS_REGISTERING (قطع إضافية): تُغلق دورة الإصلاح الحالية دون حذف فواتيرها. */
    public void closeRepairCycleForNewParts(Integer requestId) {
        repairCycleRepo.findTopByRequest_IdAndEndedAtIsNullOrderByCycleNumberDesc(requestId)
                .ifPresent(open -> {
                    open.setEndedAt(LocalDateTime.now());
                    open.setEndReason(RepairCycleEndReason.NEW_PARTS);
                    repairCycleRepo.save(open);
                });
    }

    @Transactional
    public InvoiceDto uploadRepairInvoice(Integer requestId, MultipartFile file, String note,
                                          Employee technician) {
        CarServiceRequest request = lockRequest(requestId);
        validateTechnician(request, technician);
        if (request.getStaffStatus() != StaffRequestStatus.REPAIRING) {
            throw new ApiException("فاتورة الإصلاح تُرفق أثناء مرحلة «جاري الإصلاح» فقط");
        }
        RepairCycle cycle = repairCycleRepo
                .findTopByRequest_IdAndEndedAtIsNullOrderByCycleNumberDesc(requestId)
                // طلب دخل الإصلاح قبل هذه الميزة: تُفتح له دورة الآن لربط الفاتورة بها
                .orElseGet(() -> startRepairCycle(request, technician));

        InvoiceFileStorage.Checked checked = storage.check(file);
        if (invoiceRepo.existsByRepairCycle_IdAndContentSha256(cycle.getId(), checked.sha256())) {
            throw new ApiException(DUPLICATE_REPAIR_INVOICE_MESSAGE, 409);
        }
        RequestInvoice invoice = newInvoice(request, InvoiceType.REPAIR, technician, note,
                storage.store(checked, request.getId(), originalName(file)));
        invoice.setRepairCycle(cycle);
        invoice.setReport(cycle.getReport());
        persistInvoice(invoice, DUPLICATE_REPAIR_INVOICE_MESSAGE);
        return toInvoiceDto(invoice);
    }

    /** دورة فحص جديدة: INITIAL عند بدء الفحص الأول، TEST_FAILED عند الرجوع من «قيد الاختبار». */
    public InspectionCycle startInspectionCycle(CarServiceRequest request, Employee employee,
                                                InspectionCycleTrigger trigger) {
        LocalDateTime now = LocalDateTime.now();
        InspectionCycle last = inspectionCycleRepo.findTopByRequest_IdOrderByCycleNumberDesc(request.getId())
                .orElse(null);
        if (last == null && trigger == InspectionCycleTrigger.TEST_FAILED) {
            // طلب بدأ فحصه قبل هذه الميزة: نسجّل دورته الأولى أولًا حتى يبقى الترقيم صحيحًا
            last = new InspectionCycle();
            last.setRequest(request);
            last.setCycleNumber(1);
            last.setTrigger(InspectionCycleTrigger.INITIAL);
            last.setStartedAt(request.getInspectionAt());
            last = inspectionCycleRepo.save(last);
        }
        if (last != null && last.getEndedAt() == null) {
            last.setEndedAt(now);
            inspectionCycleRepo.save(last);
        }
        InspectionCycle cycle = new InspectionCycle();
        cycle.setRequest(request);
        cycle.setCycleNumber(last == null ? 1 : last.getCycleNumber() + 1);
        cycle.setTrigger(trigger);
        cycle.setStartedBy(employee);
        cycle.setStartedAt(now);
        return inspectionCycleRepo.save(cycle);
    }

    public InspectionCycle currentInspectionCycle(Integer requestId) {
        return inspectionCycleRepo.findTopByRequest_IdOrderByCycleNumberDesc(requestId).orElse(null);
    }

    // =========================================================
    // تاريخ الدورات
    // =========================================================

    @Transactional(readOnly = true)
    public RequestCyclesDto getCycles(Integer requestId, User user) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        boolean allowed = user != null && (user.getRole() == UserRole.ADMIN
                || (user.getEmployee() != null
                && (sameEmployee(user.getEmployee(), request.getAssignedTechnician())
                || sameEmployee(user.getEmployee(), request.getAssignedPricingEmployee()))));
        if (!allowed) {
            throw new ApiException("غير مصرح لك", 403);
        }
        List<RequestReport> reports = reportRepo.findByRequest_IdOrderByCreatedAtAsc(requestId);

        RequestCyclesDto dto = new RequestCyclesDto();
        dto.setRequestId(requestId);
        dto.setInspectionCycles(inspectionCycleRepo.findByRequest_IdOrderByCycleNumberAsc(requestId).stream()
                .map(c -> {
                    RequestCyclesDto.InspectionCycleItem i = new RequestCyclesDto.InspectionCycleItem();
                    i.setId(c.getId());
                    i.setCycleNumber(c.getCycleNumber());
                    i.setTrigger(c.getTrigger());
                    i.setStartedAt(c.getStartedAt());
                    i.setEndedAt(c.getEndedAt());
                    return i;
                }).toList());
        dto.setPricingCycles(pricingCycleRepo.findByRequest_IdOrderByCycleNumberAsc(requestId).stream()
                .map(c -> {
                    RequestCyclesDto.PricingCycleItem i = new RequestCyclesDto.PricingCycleItem();
                    i.setId(c.getId());
                    i.setCycleNumber(c.getCycleNumber());
                    i.setInspectionCycleNumber(c.getInspectionCycle() == null ? null
                            : c.getInspectionCycle().getCycleNumber());
                    i.setStatus(c.getStatus());
                    i.setPricingEmployeeName(name(c.getPricingEmployee()));
                    i.setSentAt(c.getSentAt());
                    i.setPricedAt(c.getPricedAt());
                    i.setReportIds(reports.stream()
                            .filter(r -> r.getPricingCycle() != null
                                    && Objects.equals(r.getPricingCycle().getId(), c.getId()))
                            .map(RequestReport::getId).toList());
                    return i;
                }).toList());
        dto.setPurchaseTasks(purchaseRepo.findByRequest_IdOrderBySentAtAscIdAsc(requestId).stream()
                .map(t -> {
                    RequestCyclesDto.PurchaseTaskItem i = new RequestCyclesDto.PurchaseTaskItem();
                    i.setId(t.getId());
                    i.setReportId(t.getReport().getId());
                    i.setReportNumber(t.getReport().getReportNumber());
                    i.setPricingEmployeeName(name(t.getPricingEmployee()));
                    i.setSentAt(t.getSentAt());
                    i.setCompletedAt(t.getCompletedAt());
                    i.setInvoiceCount(invoiceRepo.findByPurchaseTask_IdOrderByUploadedAtAscIdAsc(t.getId()).size());
                    return i;
                }).toList());
        dto.setRepairCycles(repairCycleRepo.findByRequest_IdOrderByCycleNumberAsc(requestId).stream()
                .map(c -> {
                    RequestCyclesDto.RepairCycleItem i = new RequestCyclesDto.RepairCycleItem();
                    i.setId(c.getId());
                    i.setCycleNumber(c.getCycleNumber());
                    i.setReportId(c.getReport() == null ? null : c.getReport().getId());
                    i.setPurchaseTaskId(c.getPurchaseTask() == null ? null : c.getPurchaseTask().getId());
                    i.setStartedAt(c.getStartedAt());
                    i.setEndedAt(c.getEndedAt());
                    i.setEndReason(c.getEndReason());
                    i.setInvoiceCount(invoiceRepo.findByRepairCycle_IdOrderByUploadedAtAscIdAsc(c.getId()).size());
                    return i;
                }).toList());
        return dto;
    }

    // =========================================================
    // Helpers
    // =========================================================

    private CarServiceRequest lockRequest(Integer requestId) {
        return requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
    }

    static void validateTechnician(CarServiceRequest request, Employee technician) {
        if (technician == null || technician.getEmployeeRole() != EmployeeRole.TECHNICIAN) {
            throw new ApiException("غير مصرح لك بتنفيذ العملية", 403);
        }
        if (!sameEmployee(technician, request.getAssignedTechnician())) {
            throw new ApiException("هذا الطلب غير مسند إليك", 403);
        }
    }

    static boolean sameEmployee(Employee a, Employee b) {
        return a != null && b != null && a.getId() != null && a.getId().equals(b.getId());
    }

    /**
     * يحفظ سجل الفاتورة بعد كتابة ملفها. لو رُفض الحفظ (قيد التكرار الفريد في قاعدة البيانات)
     * يُحذف الملف وتُرجع رسالة التكرار الواضحة؛ ولو تراجعت المعاملة لاحقًا يُحذف الملف أيضًا،
     * فلا تبقى ملفات بلا سجل.
     */
    private void persistInvoice(RequestInvoice invoice, String duplicateMessage) {
        String key = invoice.getStorageKey();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        storage.deleteQuietly(key);
                    }
                }
            });
        }
        try {
            invoiceRepo.save(invoice);
            invoiceRepo.flush();
        } catch (DataIntegrityViolationException e) {
            storage.deleteQuietly(key);
            throw new ApiException(duplicateMessage, 409);
        } catch (RuntimeException e) {
            storage.deleteQuietly(key);
            throw e;
        }
    }

    private RequestInvoice newInvoice(CarServiceRequest request, InvoiceType type, Employee uploader,
                                      String note, InvoiceFileStorage.StoredFile stored) {
        RequestInvoice invoice = new RequestInvoice();
        invoice.setRequest(request);
        invoice.setType(type);
        invoice.setUploadedBy(uploader);
        invoice.setStorageKey(stored.storageKey());
        invoice.setContentSha256(stored.sha256());
        invoice.setSizeBytes(stored.size());
        invoice.setContentType(stored.contentType());
        invoice.setOriginalName(stored.originalName());
        invoice.setNote(trim(note));
        invoice.setUploadedAt(LocalDateTime.now());
        return invoice;
    }

    private PurchaseTaskDto toDto(PurchaseTask task, User viewer) {
        PurchaseTaskDto dto = new PurchaseTaskDto();
        RequestReport report = task.getReport();
        dto.setTaskId(task.getId());
        dto.setRequestId(task.getRequest().getId());
        dto.setOrderNumber(task.getRequest().getOrderNumber());
        dto.setReportId(report.getId());
        dto.setReportNumber(report.getReportNumber());
        dto.setReportVersion(report.getVersion());
        dto.setPricingCycleNumber(task.getPricingCycle() == null ? null : task.getPricingCycle().getCycleNumber());
        dto.setTechnicianId(task.getTechnician() == null ? null : task.getTechnician().getId());
        dto.setTechnicianName(name(task.getTechnician()));
        dto.setPricingEmployeeId(task.getPricingEmployee() == null ? null : task.getPricingEmployee().getId());
        dto.setPricingEmployeeName(name(task.getPricingEmployee()));
        dto.setSentAt(task.getSentAt());
        dto.setCompletedAt(task.getCompletedAt());
        dto.setCompleted(task.isCompleted());
        dto.setNote(task.getNote());
        dto.setParts(purchasableParts(report).stream()
                .sorted(Comparator.comparing(s -> s.part().getId()))
                .map(s -> {
                    PurchasePartDto p = new PurchasePartDto();
                    p.setPartId(s.part().getId());
                    p.setWorkingPartId(s.key());
                    p.setName(s.part().getName());
                    p.setType(s.part().getType());
                    p.setQuantity(s.part().getQuantity());
                    p.setNotes(s.part().getNotes());
                    return p;
                }).toList());
        List<RequestInvoice> invoices = task.getId() == null ? List.of()
                : invoiceRepo.findByPurchaseTask_IdOrderByUploadedAtAscIdAsc(task.getId());
        dto.setInvoiceCount(invoices.size());
        dto.setInvoices(invoices.stream()
                .filter(i -> accessPolicy.canView(viewer, i))
                .map(RepairFlowService::toInvoiceDto)
                .toList());
        return dto;
    }

    public static InvoiceDto toInvoiceDto(RequestInvoice invoice) {
        InvoiceDto dto = new InvoiceDto();
        dto.setId(invoice.getId());
        dto.setRequestId(invoice.getRequest().getId());
        dto.setType(invoice.getType());
        dto.setPurchaseTaskId(invoice.getPurchaseTask() == null ? null : invoice.getPurchaseTask().getId());
        dto.setRepairCycleId(invoice.getRepairCycle() == null ? null : invoice.getRepairCycle().getId());
        dto.setRepairCycleNumber(invoice.getRepairCycle() == null ? null
                : invoice.getRepairCycle().getCycleNumber());
        dto.setReportId(invoice.getReport() == null ? null : invoice.getReport().getId());
        dto.setReportNumber(invoice.getReport() == null ? null : invoice.getReport().getReportNumber());
        dto.setUploadedByEmployeeId(invoice.getUploadedBy() == null ? null : invoice.getUploadedBy().getId());
        dto.setUploadedByName(name(invoice.getUploadedBy()));
        dto.setOriginalName(invoice.getOriginalName());
        dto.setContentType(invoice.getContentType());
        dto.setSizeBytes(invoice.getSizeBytes());
        dto.setNote(invoice.getNote());
        dto.setUploadedAt(invoice.getUploadedAt());
        dto.setDownloadPath(invoice.getId() == null ? null
                : "/api/v1/tears/invoices/" + invoice.getId() + "/download");
        return dto;
    }

    private void saveHistory(CarServiceRequest request, Integer changedBy, StaffRequestStatus previous) {
        RequestStatusHistory history = new RequestStatusHistory();
        history.setRequest(request);
        history.setPreviousStaffStatus(previous);
        history.setStaffStatus(request.getStaffStatus());
        history.setCustomerStatus(request.getCustomerStatus());
        history.setPricingStatus(request.getPricingStatus());
        history.setChangedBy(changedBy);
        history.setChangedAt(LocalDateTime.now());
        historyRepo.save(history);
    }

    private void notify(Employee employee, NotificationType type, String title, String body,
                        String titleEn, String bodyEn, CarServiceRequest request, String dedupKey) {
        if (employee == null || employee.getUser() == null) {
            return;
        }
        notificationService.sendForRequest(employee.getUser(), type, NotificationCategory.REQUEST, request,
                title, body, titleEn, bodyEn, dedupKey);
    }

    private static String name(Employee employee) {
        return employee == null || employee.getUser() == null ? null : employee.getUser().getFullName();
    }

    private static String originalName(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null) {
            return null;
        }
        name = name.replace("\\", "/");
        name = name.substring(name.lastIndexOf('/') + 1);
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private static String trim(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String t = value.trim();
        return t.length() > 500 ? t.substring(0, 500) : t;
    }
}
