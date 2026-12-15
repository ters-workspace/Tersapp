package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.Enums.LegacyPaymentSource;
import org.example.tears.Enums.PartChangeAction;
import org.example.tears.Enums.PaymentIntentType;
import org.example.tears.Enums.PaymentItemStatus;
import org.example.tears.Enums.PaymentStatus;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * قواعد مشتركة لدورة القطع والتسعير والتقارير، بدون أي تبعية على خدمات أخرى
 * (حتى لا تنشأ حلقات بين PartsService و PricingAssignmentService و RequestPricingService).
 *
 * المفاهيم:
 * - "قطع العمل": صفوف request_part حيث report_id IS NULL. هي ما يعدّله الفني ويسعّره المسعّر.
 * - "نسخة التقرير": صفوف request_part حيث report_id = التقرير. مجمّدة ولا تُعدّل ولا تُحذف.
 * - "دورة التسعير": كل إرسال للقطع لموظف التسعير (pricing_cycle).
 */
@Service
@RequiredArgsConstructor
public class RepairCycleService {

    public static final double VAT_RATE = 0.15;

    private final RequestPartRepository partRepo;
    private final RequestPartChangeRepository partChangeRepo;
    private final PricingCycleRepository cycleRepo;
    private final RequestReportRepository reportRepo;
    private final RequestApprovalRepository approvalRepo;
    private final PaymentIntentPartRepository paymentItemRepo;
    private final PaymentIntentRepository paymentIntentRepo;

    public List<RequestPart> workingParts(Integer requestId) {
        return partRepo.findByRequest_IdAndReportIsNullOrderByIdAsc(requestId);
    }

    public Optional<PricingCycle> currentCycle(Integer requestId) {
        return cycleRepo.findTopByRequest_IdOrderByCycleNumberDesc(requestId);
    }

    /** هل اعتمد العميل آخر تقرير؟ بعد الاعتماد لا تُعدّل القطع في مرحلة التقرير. */
    public boolean isLatestReportApproved(Integer requestId) {
        return reportRepo.findByRequest_IdAndLatestTrue(requestId)
                .flatMap(report -> approvalRepo.findByReport_Id(report.getId()))
                .map(approval -> Boolean.TRUE.equals(approval.getApproved()))
                .orElse(false);
    }

    /**
     * التعديل على القطع مسموح لموظف الصيانة قبل موافقة العميل:
     * - PARTS_REGISTERING: تسجيل وتعديل وحذف (بدون أسعار).
     * - REPORT_WRITING: مراجعة بعد التسعير، ويشمل تعديل الأسعار، ما لم يعتمد العميل آخر تقرير.
     */
    public void assertPartsEditable(CarServiceRequest request) {
        StaffRequestStatus status = request.getStaffStatus();
        if (status != StaffRequestStatus.PARTS_REGISTERING
                && status != StaffRequestStatus.REPORT_WRITING) {
            throw new ApiException("لا يمكن تعديل القطع في هذه المرحلة");
        }
        // تقرير قديم اعتُمد ودُفع كاملًا قبل الدفع لكل قطعة (لا توجد سجلات دفع للقطع): يبقى القفل القديم
        if (status == StaffRequestStatus.REPORT_WRITING && isLatestReportApproved(request.getId())
                && paymentItemRepo.findByRequest_IdOrderByCreatedAtAscIdAsc(request.getId()).isEmpty()) {
            throw new ApiException("اعتمد العميل التقرير؛ لا يمكن تعديل القطع");
        }
    }

    // =========================================================
    // هوية القطعة وحالة سدادها
    // =========================================================

    /**
     * هوية القطعة عبر الإصدارات: قطعة العمل الأصلية.
     * نسخة تقرير حديثة → sourcePartId، قطعة عمل → id، نسخة قديمة بلا مصدر → id النسخة نفسها.
     */
    public static Integer paymentKey(RequestPart part) {
        if (part.getReport() != null && part.getSourcePartId() != null) {
            return part.getSourcePartId();
        }
        return part.getId();
    }

    public boolean isPartPaid(RequestPart part) {
        return paymentItemRepo.existsBySettledPartId(paymentKey(part));
    }

    /** هل القطعة ضمن محاولة دفع قائمة (لم تنته صلاحيتها ولم تُؤكد)؟ */
    public boolean isPartPaymentInProgress(RequestPart part) {
        LocalDateTime now = org.example.tears.Model.TimeUtil.now(); // نفس توقيت إنشاء المحاولة (الرياض)
        return paymentItemRepo.findBySourcePartIdInAndStatus(
                        List.of(paymentKey(part)), PaymentItemStatus.PENDING)
                .stream()
                .map(PaymentIntentPart::getPaymentIntent)
                .anyMatch(intent -> isActive(intent, now));
    }

    public static boolean isActive(PaymentIntent intent, LocalDateTime now) {
        return intent != null
                && (intent.getPaymentStatus() == PaymentStatus.INITIATED
                || intent.getPaymentStatus() == PaymentStatus.PENDING)
                && intent.getExpiresAt() != null
                && intent.getExpiresAt().isAfter(now);
    }

    /** القطعة المدفوعة (أو قيد الدفع) محمية من تعديل الاسم/النوع/الكمية/السعر/الأجور ومن الحذف. */
    public void assertPartNotLocked(RequestPart workingPart) {
        if (isPartPaid(workingPart)) {
            throw new ApiException("القطعة \"" + workingPart.getName()
                    + "\" مدفوعة؛ لا يمكن تعديلها أو حذفها أو إعادة تسعيرها");
        }
        if (isPartPaymentInProgress(workingPart)) {
            throw new ApiException("القطعة \"" + workingPart.getName()
                    + "\" ضمن عملية دفع قائمة؛ لا يمكن تعديلها الآن");
        }
    }

    /**
     * طلب قديم دُفع تقريره كاملًا (قبل الدفع لكل قطعة): عند بدء دورة قطع جديدة تُسجَّل قطع العمل
     * الحالية مدفوعةً بنفس محاولة الدفع القديمة، حتى لا تُحتسب مرة أخرى في التقرير التالي.
     * بعد اعتماد التقرير القديم كانت القطع مقفلة، فقطع العمل الحالية هي ما دُفع فعلًا.
     */
    public void backfillLegacyFullPayment(CarServiceRequest request) {
        if (!request.isFinalPaid()
                || !paymentItemRepo.findByRequest_IdOrderByCreatedAtAscIdAsc(request.getId()).isEmpty()) {
            return;
        }
        RequestReport report = reportRepo.findByRequest_IdAndLatestTrue(request.getId()).orElse(null);
        if (report == null || !isLatestReportApproved(request.getId())) {
            // مدفوع نهائيًا بلا سجلات دفع للقطع وبلا تقرير معتمد: لا نعرف أي القطع دُفعت.
            // اعتبارها غير مدفوعة قد يحصّل ثمنها مرة ثانية، فيُوقف حتى تُرحَّل يدويًا (database/04d).
            throw new ApiException(
                    "طلب قديم مدفوع بدون سجل دفع للقطع؛ يلزم مراجعة الإدارة قبل إضافة قطع أو إصدار تقرير جديد");
        }
        PaymentIntent paid = paymentIntentRepo
                .findByReport_IdAndTypeOrderByCreatedAtDescIdDesc(report.getId(), PaymentIntentType.FINAL_PAYMENT)
                .stream()
                .filter(intent -> intent.getPaymentStatus() == PaymentStatus.PAID)
                .findFirst()
                .orElseThrow(() -> new ApiException(
                        "طلب قديم مدفوع بدون سجل دفع مرتبط بالتقرير؛ يلزم مراجعة الإدارة قبل إضافة قطع جديدة"));
        LocalDateTime now = LocalDateTime.now();
        for (RequestPart part : workingParts(request.getId())) {
            if (paymentItemRepo.existsBySettledPartId(part.getId())) {
                continue;
            }
            PaymentIntentPart item = new PaymentIntentPart();
            item.setPaymentIntent(paid);
            item.setLegacySource(LegacyPaymentSource.LEGACY_INTENT);
            item.setRequest(request);
            item.setReport(report);
            item.setPart(part);
            item.setSourcePartId(part.getId());
            item.setPricingCycle(report.getPricingCycle());
            item.setLineAmount(lineAmount(part));
            item.setStatus(PaymentItemStatus.PAID);
            item.setSettledPartId(part.getId());
            item.setCreatedAt(now);
            item.setSettledAt(paid.getPaidAt() == null ? now : paid.getPaidAt());
            paymentItemRepo.save(item);
        }
    }

    public boolean hasPaidParts(Integer requestId) {
        return paymentItemRepo.existsByRequest_IdAndStatus(requestId, PaymentItemStatus.PAID);
    }

    /**
     * سداد قطعة على نسخة تقرير قديمة لا تحمل معرّف قطعة العمل (source_part_id IS NULL):
     * لا يمكن ربطه بقطعة العمل دون مطابقة بالاسم، فيُمنع إصدار تقرير جديد حتى تراجعه الإدارة.
     */
    public boolean hasUnmappedLegacySettlement(Integer requestId) {
        return paymentItemRepo.findByRequest_IdAndStatus(requestId, PaymentItemStatus.PAID).stream()
                .anyMatch(item -> item.getPart() != null
                        && item.getPart().getReport() != null
                        && item.getPart().getSourcePartId() == null);
    }

    /** سعر الوحدة × الكمية + الأجور (قبل الخصم والضريبة). */
    public static double lineAmount(RequestPart part) {
        int price = part.getFinalPrice() == null ? 0 : part.getFinalPrice();
        int quantity = part.getQuantity() == null ? 0 : part.getQuantity();
        int labor = LaborCostPolicy.laborTotal(part);
        return (double) price * quantity + labor;
    }

    public void recordPartChange(CarServiceRequest request,
                                 Integer partId,
                                 PartChangeAction action,
                                 Employee employee,
                                 String oldValue,
                                 String newValue) {
        recordPartChange(request, partId, action,
                employee == null ? null : employee.getId(),
                employee == null || employee.getEmployeeRole() == null
                        ? null : employee.getEmployeeRole().name(),
                oldValue, newValue);
    }

    public void recordPartChange(CarServiceRequest request,
                                 Integer partId,
                                 PartChangeAction action,
                                 Integer changedBy,
                                 String changedByRole,
                                 String oldValue,
                                 String newValue) {
        RequestPartChange change = new RequestPartChange();
        change.setRequest(request);
        change.setPartId(partId);
        change.setPricingCycle(currentCycle(request.getId()).orElse(null));
        change.setAction(action);
        change.setChangedBy(changedBy);
        change.setChangedByRole(changedByRole);
        change.setRequestStatus(request.getStaffStatus());
        change.setOldValue(oldValue);
        change.setNewValue(newValue);
        change.setChangedAt(LocalDateTime.now());
        partChangeRepo.save(change);
    }

    public List<RequestPartChange> partHistory(Integer requestId) {
        return partChangeRepo.findByRequest_IdOrderByChangedAtAscIdAsc(requestId);
    }

    /** هل تغيّرت القطع بعد إنشاء التقرير؟ (عندها التقرير لا يطابق القطع ولا يجوز إرساله) */
    public boolean partsChangedSince(Integer requestId, LocalDateTime since) {
        return since != null && partChangeRepo.existsByRequest_IdAndChangedAtAfterAndActionIn(
                requestId, since, PartChangeAction.PART_EDITS);
    }

    /**
     * يرى العميل التقرير فقط بعد أن يرسله موظف الصيانة.
     * التقارير القديمة (قبل دورات التسعير، pricing_cycle_id = NULL) كانت تظهر للعميل
     * فور التسعير، فتبقى ظاهرة كما كانت حتى لا تختفي طلبات قائمة.
     */
    public static boolean isVisibleToCustomer(RequestReport report) {
        return report != null && (report.isSent() || report.getPricingCycle() == null);
    }

    /** آخر تقرير يحق للعميل رؤيته: الأحدث إن كان مرئيًا، وإلا آخر تقرير مُرسل. */
    public Optional<RequestReport> latestCustomerVisibleReport(Integer requestId) {
        Optional<RequestReport> latest = reportRepo.findByRequest_IdAndLatestTrue(requestId);
        if (latest.isPresent() && isVisibleToCustomer(latest.get())) {
            return latest;
        }
        return reportRepo.findTopByRequest_IdAndSentTrueOrderByVersionDesc(requestId);
    }

    /** ينسخ قطع العمل الحالية كنسخة مجمّدة مرتبطة بالتقرير (لا تُعدّل لاحقًا). */
    public List<RequestPart> snapshotParts(CarServiceRequest request, RequestReport report) {
        List<RequestPart> copies = new java.util.ArrayList<>();
        for (RequestPart source : workingParts(request.getId())) {
            RequestPart copy = new RequestPart();
            copy.setRequest(request);
            copy.setReport(report);
            copy.setName(source.getName());
            copy.setType(source.getType());
            copy.setQuantity(source.getQuantity());
            copy.setNotes(source.getNotes());
            copy.setFinalPrice(source.getFinalPrice());
            copy.setLaborCost(source.getLaborCost());
            copy.setPriced(source.getPriced());
            copy.setSourcePartId(source.getId());
            copies.add(partRepo.save(copy));
        }
        return copies;
    }

    public static String describe(RequestPart part) {
        if (part == null) return null;
        return "name=" + part.getName()
                + "; type=" + part.getType()
                + "; quantity=" + part.getQuantity()
                + "; unitPrice=" + part.getFinalPrice()
                + "; laborCost=" + part.getLaborCost()
                + "; priced=" + part.getPriced()
                + "; notes=" + part.getNotes();
    }

    /** نفس حساب التسعير السابق: (القطع × الكمية + الأجور) - الكوبون، ثم ضريبة 15%. */
    public Totals calculateTotals(CarServiceRequest request, List<RequestPart> parts) {
        double partsPrice = 0;
        double labor = 0;
        for (RequestPart part : parts) {
            int price = part.getFinalPrice() == null ? 0 : part.getFinalPrice();
            int quantity = part.getQuantity() == null ? 0 : part.getQuantity();
            partsPrice += (double) price * quantity;
            labor += LaborCostPolicy.laborTotal(part);
        }
        return totalsForSubtotal(request, partsPrice + labor);
    }

    /** الخصم (كوبون الطلب) والضريبة لمبلغ قبل الخصم. */
    public Totals totalsForSubtotal(CarServiceRequest request, double subtotal) {
        double discount = 0;
        Coupon coupon = request.getCoupon();
        if (coupon != null) {
            if (coupon.getDiscountPercentage() != null) {
                discount = subtotal * coupon.getDiscountPercentage() / 100.0;
                if (coupon.getMaxDiscountAmount() != null) {
                    discount = Math.min(discount, coupon.getMaxDiscountAmount());
                }
            }
            if (coupon.getFixedDiscount() != null) {
                discount += coupon.getFixedDiscount();
            }
            discount = Math.min(discount, subtotal);
        }
        double afterDiscount = Math.max(subtotal - discount, 0);
        double vat = afterDiscount * VAT_RATE;
        return new Totals(round(subtotal), round(discount), round(vat),
                round(afterDiscount + vat), coupon != null);
    }

    public static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public record Totals(double subtotal, double discount, double vat, double grandTotal,
                         boolean couponApplied) {}
}
