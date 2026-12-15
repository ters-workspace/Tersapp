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
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * تقارير الإصلاح يملكها موظف الصيانة:
 * بعد عودة الطلب من التسعير (REPORT_WRITING) يراجع القطع والأسعار، ثم ينشئ إصدار تقرير
 * جديدًا مرتبطًا بدورة التسعير، ثم يرسله للعميل.
 * الإصدارات السابقة لا تُحذف ولا تُستبدل؛ تبقى بـ latest=false مع نسخة قطعها ومبالغها.
 */
@Service
@RequiredArgsConstructor
public class RepairReportService {

    private final CarServiceRequestRepository requestRepo;
    private final RequestReportRepository reportRepo;
    private final RequestPartRepository partRepo;
    private final RequestApprovalRepository approvalRepo;
    private final PricingCycleRepository cycleRepo;
    private final RepairCycleService cycleService;
    private final PartsService partsService;
    private final NotificationService notificationService;
    private final SocketService socketService;
    private final RequestMapper requestMapper;

    // =========================================================
    // إنشاء إصدار تقرير
    // =========================================================
    @Transactional
    public RepairReportDto createReport(Integer requestId, Employee technician) {

        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        partsService.validateTechnician(request, technician);

        if (request.getStaffStatus() != StaffRequestStatus.REPORT_WRITING
                || request.getPricingStatus() != PricingStatus.PRICED) {
            throw new ApiException("لا يمكن إنشاء التقرير قبل انتهاء التسعير وعودة الطلب لموظف الصيانة");
        }
        // طلب قديم دُفع تقريره كاملًا: تُسجَّل قطعه مدفوعة أولًا حتى لا تُحتسب مرة أخرى
        cycleService.backfillLegacyFullPayment(request);
        if (cycleService.isLatestReportApproved(requestId) && !cycleService.hasPaidParts(requestId)) {
            throw new ApiException("اعتمد العميل التقرير الحالي؛ لا يمكن إنشاء إصدار جديد");
        }
        if (cycleService.hasUnmappedLegacySettlement(requestId)) {
            throw new ApiException("يوجد سداد على تقرير قديم غير مرتبط بقطع العمل؛ يلزم مراجعة الإدارة قبل إصدار تقرير جديد");
        }

        List<RequestPart> parts = cycleService.workingParts(requestId);
        if (parts.isEmpty()) {
            throw new ApiException("لا توجد قطع لإنشاء التقرير");
        }
        // الإصدار الجديد يعرض القطع المدفوعة سابقًا كسجل فقط؛ يجب أن توجد قطعة تحتاج قرارًا
        if (parts.stream().allMatch(cycleService::isPartPaid)) {
            throw new ApiException("كل القطع الحالية مدفوعة؛ لا توجد قطع جديدة تحتاج قرار العميل");
        }
        boolean allPriced = parts.stream().allMatch(p ->
                Boolean.TRUE.equals(p.getPriced()) && p.getFinalPrice() != null);
        if (!allPriced) {
            throw new ApiException("توجد قطع غير مسعّرة؛ أرسلها لموظف التسعير أولاً");
        }

        // طلبات قائمة سُعّرت قبل إضافة دورات التسعير: تُسجَّل دورة مكتملة لها تلقائيًا
        PricingCycle cycle = cycleService.currentCycle(requestId)
                .orElseGet(() -> legacyPricedCycle(request, technician));
        if (cycle.getStatus() != PricingCycleStatus.PRICED) {
            throw new ApiException("دورة التسعير الحالية لم تكتمل");
        }

        RequestReport previous = reportRepo.findByRequest_IdAndLatestTrue(requestId).orElse(null);
        if (previous != null
                && !previous.isSent()
                && previous.getPricingCycle() != null
                && cycle.getId().equals(previous.getPricingCycle().getId())
                && !cycleService.partsChangedSince(requestId, previous.getCreatedAt())) {
            throw new ApiException("يوجد تقرير غير مرسل مطابق للقطع الحالية؛ أرسله أو عدّل القطع أولاً");
        }

        RepairCycleService.Totals totals = cycleService.calculateTotals(request, parts);

        // إغلاق الإصدار السابق دون حذفه
        if (previous != null) {
            previous.setLatest(false);
            reportRepo.save(previous);
        }

        int version = reportRepo.findTopByRequest_IdOrderByVersionDesc(requestId)
                .map(r -> (r.getVersion() == null ? 0 : r.getVersion()) + 1)
                .orElse(1);

        LocalDateTime now = LocalDateTime.now();
        RequestReport report = new RequestReport();
        report.setRequest(request);
        report.setCreatedBy(technician);
        report.setCreatedAt(now);
        report.setVersion(version);
        report.setLatest(true);
        report.setSent(false);
        // إصدار ناتج عن طلب تعديل من العميل على الإصدار السابق
        boolean customerModification = previous != null && approvalRepo.findByReport_Id(previous.getId())
                .map(a -> a.getModificationRequestedAt() != null)
                .orElse(false);
        report.setVersionType(customerModification
                ? ReportVersionType.CUSTOMER_MODIFICATION : ReportVersionType.PRICING);
        report.setPricingCycle(cycle);
        report.setSubtotal(totals.subtotal());
        report.setDiscountAmount(totals.discount());
        report.setVatAmount(totals.vat());
        report.setGrandTotal(totals.grandTotal());
        report = reportRepo.save(report);

        report.setReportNumber("PR-" + String.format("%06d", report.getId()));
        report = reportRepo.save(report);

        List<RequestPart> snapshot = cycleService.snapshotParts(request, report);

        // سجل قرار العميل لهذا الإصدار (يُملأ لاحقًا في مرحلة موافقة العميل)
        RequestApproval approval = new RequestApproval();
        approval.setRequest(request);
        approval.setReport(report);
        approval.setApproved(null);
        approvalRepo.save(approval);

        // مبالغ الطلب الحالية = مبالغ آخر إصدار (كل قطعه). المستحق الفعلي للدفع يُحسب للقطع المعتمدة
        // غير المدفوعة فقط. finalPaid يبقى true إن سُدّدت قطع سابقًا (يمنع الإلغاء/الاسترداد كما كان).
        request.setOriginalPrice(totals.subtotal());
        request.setDiscount(totals.discount());
        request.setVatAmount(totals.vat());
        request.setFinalPrice((int) Math.round(totals.grandTotal()));
        request.setCouponValid(totals.couponApplied());
        if (!cycleService.hasPaidParts(requestId)) {
            request.setFinalPaid(false);
        }
        request.setReportWrittenAt(now);
        request.setLastUpdated(now);
        requestRepo.save(request);

        socketService.send("/topic/employee-request-details/" + requestId,
                requestMapper.toEmployeeDetailsDto(request));

        return toDto(report, snapshot, approval);
    }

    // =========================================================
    // إرسال آخر إصدار للعميل
    // =========================================================
    @Transactional
    public void sendLatestReport(Integer requestId, Employee technician) {

        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        partsService.validateTechnician(request, technician);

        sendLatest(request, technician);
    }

    /**
     * الإدارة ترسل تقرير التسعير للعميل (ومنها إعادة الإرسال بعد معالجة تذكرة وإصدار نسخة جديدة).
     * نفس شروط إرسال موظف الصيانة؛ النسخ السابقة لا تُعدّل ولا تُحذف.
     */
    @Transactional
    public void adminSendLatestReport(Integer requestId, User admin) {
        if (admin == null || admin.getRole() != UserRole.ADMIN) {
            throw new ApiException("هذه العملية خاصة بالإدارة", 403);
        }
        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        sendLatest(request, admin.getEmployee());
    }

    private void sendLatest(CarServiceRequest request, Employee sender) {
        Integer requestId = request.getId();

        if (request.getStaffStatus() != StaffRequestStatus.REPORT_WRITING
                || request.getPricingStatus() != PricingStatus.PRICED) {
            throw new ApiException("يجب إنهاء التسعير أولاً");
        }

        RequestReport report = reportRepo.findByRequest_IdAndLatestTrue(requestId)
                .orElseThrow(() -> new ApiException("لا يوجد تقرير؛ أنشئ التقرير أولاً"));

        if (report.isSent()) {
            throw new ApiException("تم إرسال التقرير مسبقاً");
        }
        if (report.getGrandTotal() != null ? report.getGrandTotal() <= 0
                : request.getFinalPrice() == null || request.getFinalPrice() <= 0) {
            throw new ApiException("لا يمكن إرسال تقرير بدون سعر نهائي");
        }
        if (cycleService.partsChangedSince(requestId, report.getCreatedAt())) {
            throw new ApiException("عُدّلت القطع بعد إنشاء التقرير؛ أنشئ إصدارًا جديدًا قبل الإرسال");
        }

        LocalDateTime now = LocalDateTime.now();
        report.setSent(true);
        report.setSentAt(now);
        report.setSentBy(sender);
        reportRepo.save(report);

        request.setCustomerStatus(CustomerRequestStatus.WAITING_APPROVAL);
        request.setReportSentAt(now);
        request.setLastUpdated(now);
        requestRepo.save(request);

        socketService.send("/topic/employee-request-details/" + requestId,
                requestMapper.toEmployeeDetailsDto(request));

        // «نحتاج موافقتك»: مرة واحدة لكل إصدار تقرير
        notificationService.notifyRequestCustomer(request, NotificationTemplate.EXTRA_COST_APPROVAL, null,
                "REPORT_SENT:" + report.getId());
    }

    // =========================================================
    // التاريخ: كل الإصدارات + دورات التسعير + سجل تعديل القطع
    // =========================================================
    @Transactional(readOnly = true)
    public List<RepairReportDto> getReportHistory(Integer requestId, Employee technician) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        partsService.validateTechnician(request, technician);

        List<RequestReport> reports = reportRepo.findByRequest_IdOrderByCreatedAtAsc(requestId);
        Map<Integer, RequestApproval> approvals = reports.isEmpty() ? Map.of()
                : approvalRepo.findByReport_IdIn(reports.stream().map(RequestReport::getId).toList())
                .stream()
                .collect(Collectors.toMap(a -> a.getReport().getId(), Function.identity(), (a, b) -> a));

        return reports.stream()
                .map(r -> toDto(r, partRepo.findByReport_Id(r.getId()), approvals.get(r.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PricingCycleDto> getPricingCycles(Integer requestId, Employee technician) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        partsService.validateTechnician(request, technician);
        return cycleRepo.findByRequest_IdOrderByCycleNumberAsc(requestId).stream().map(c -> {
            PricingCycleDto dto = new PricingCycleDto();
            dto.setId(c.getId());
            dto.setCycleNumber(c.getCycleNumber());
            dto.setStatus(c.getStatus());
            dto.setTechnicianId(c.getTechnician() == null ? null : c.getTechnician().getId());
            dto.setPricingEmployeeId(c.getPricingEmployee() == null ? null : c.getPricingEmployee().getId());
            dto.setSentAt(c.getSentAt());
            dto.setStartedAt(c.getStartedAt());
            dto.setPricedAt(c.getPricedAt());
            return dto;
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<PartChangeDto> getPartHistory(Integer requestId, Employee technician) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        partsService.validateTechnician(request, technician);
        return cycleService.partHistory(requestId).stream().map(c -> {
            PartChangeDto dto = new PartChangeDto();
            dto.setId(c.getId());
            dto.setPartId(c.getPartId());
            dto.setAction(c.getAction());
            dto.setChangedBy(c.getChangedBy());
            dto.setChangedByRole(c.getChangedByRole());
            dto.setRequestStatus(c.getRequestStatus());
            dto.setPricingCycleNumber(c.getPricingCycle() == null ? null : c.getPricingCycle().getCycleNumber());
            dto.setOldValue(c.getOldValue());
            dto.setNewValue(c.getNewValue());
            dto.setChangedAt(c.getChangedAt());
            return dto;
        }).toList();
    }

    private PricingCycle legacyPricedCycle(CarServiceRequest request, Employee technician) {
        PricingCycle cycle = new PricingCycle();
        cycle.setRequest(request);
        cycle.setCycleNumber(1);
        cycle.setTechnician(technician);
        cycle.setPricingEmployee(request.getAssignedPricingEmployee());
        cycle.setStatus(PricingCycleStatus.PRICED);
        cycle.setSentAt(request.getPricingAt());
        cycle.setStartedAt(request.getPricingAt());
        cycle.setPricedAt(request.getPricingCompletedAt() != null
                ? request.getPricingCompletedAt() : LocalDateTime.now());
        return cycleRepo.save(cycle);
    }

    private RepairReportDto toDto(RequestReport report, List<RequestPart> parts, RequestApproval approval) {
        RepairReportDto dto = new RepairReportDto();
        dto.setReportId(report.getId());
        dto.setReportNumber(report.getReportNumber());
        dto.setVersion(report.getVersion());
        dto.setVersionType(report.getVersionType());
        dto.setLatest(report.getLatest());
        dto.setSent(report.isSent());
        dto.setCreatedAt(report.getCreatedAt());
        dto.setSentAt(report.getSentAt());
        dto.setCreatedById(report.getCreatedBy() == null ? null : report.getCreatedBy().getId());
        PricingCycle cycle = report.getPricingCycle();
        if (cycle != null) {
            dto.setPricingCycleId(cycle.getId());
            dto.setPricingCycleNumber(cycle.getCycleNumber());
            dto.setPricingEmployeeId(cycle.getPricingEmployee() == null ? null : cycle.getPricingEmployee().getId());
        }
        dto.setSubtotal(report.getSubtotal());
        dto.setDiscountAmount(report.getDiscountAmount());
        dto.setVatAmount(report.getVatAmount());
        dto.setGrandTotal(report.getGrandTotal());
        dto.setApproved(approval == null ? null : approval.getApproved());
        dto.setParts(parts.stream().map(p -> {
            PartReportDto row = new PartReportDto();
            row.setPartId(p.getId());
            row.setName(p.getName());
            row.setType(p.getType());
            row.setQuantity(p.getQuantity());
            row.setFinalPrice(p.getFinalPrice());
            row.setLaborCost(p.getLaborCost());
            row.setPriced(Boolean.TRUE.equals(p.getPriced()));
            row.setNotes(p.getNotes());
            row.setTotalPrice(p.getFinalPrice() == null || p.getQuantity() == null
                    ? null : p.getFinalPrice() * p.getQuantity());
            return row;
        }).toList());
        return dto;
    }
}
