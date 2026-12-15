package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.Enums.*;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * حالة قرارات القطع وسدادها، واختيار القطع القابلة للدفع، وتأكيد السداد.
 *
 * - القرار مرتبط بصف القطعة داخل إصدار التقرير (request_part_decision).
 * - السداد مرتبط بهوية القطعة عبر الإصدارات (قطعة العمل) عبر payment_intent_part،
 *   فلا تُحتسب القطعة المدفوعة مرة أخرى في إصدار أو دورة لاحقة.
 * - القطعة لا تُعتبر مدفوعة إلا بعد تأكيد مزود الدفع أو خصم المحفظة (settle).
 */
@Service
@RequiredArgsConstructor
public class PartPaymentService {

    private final RequestReportRepository reportRepo;
    private final RequestPartRepository partRepo;
    private final RequestApprovalRepository approvalRepo;
    private final RequestPartDecisionRepository decisionRepo;
    private final PaymentIntentPartRepository paymentItemRepo;
    private final PaymentIntentRepository paymentIntentRepo;
    private final RepairCycleService cycleService;

    // =========================================================
    // الإصدار الذي يقبل القرارات والدفع
    // =========================================================

    /** آخر إصدار، بشرط أن يكون مرسلًا للعميل وغير متجاوز بتعديلات الفني، وقبل بدء الإصلاح. */
    public RequestReport currentDecidableReport(CarServiceRequest request) {
        if (request.getCustomerStatus() == CustomerRequestStatus.CANCELED) {
            throw new ApiException("الطلب ملغي");
        }
        StaffRequestStatus staff = request.getStaffStatus();
        if (staff == StaffRequestStatus.PURCHASING
                || staff == StaffRequestStatus.REPAIRING
                || staff == StaffRequestStatus.DELIVERY_IN_PROGRESS
                || staff == StaffRequestStatus.DELIVERED) {
            throw new ApiException("لا يمكن تعديل قرارات التقرير أو الدفع بعد بدء الإصلاح");
        }
        RequestReport latest = reportRepo.findByRequest_IdAndLatestTrue(request.getId())
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        if (!RepairCycleService.isVisibleToCustomer(latest)) {
            throw new ApiException("التقرير قيد التحديث من موظف الصيانة ولم يُرسل بعد");
        }
        if (cycleService.partsChangedSince(request.getId(), latest.getCreatedAt())) {
            throw new ApiException("يعدّل موظف الصيانة القطع حاليًا؛ انتظر الإصدار الجديد من التقرير");
        }
        assertLegacySettlementKnown(request, latest);
        return latest;
    }

    /**
     * طلب مدفوع نهائيًا بالمسار القديم دون أي سجل دفع للقطع، ودون محاولة دفع كامل مدفوعة لهذا التقرير:
     * لا نعرف ما دُفع، فاعتبار القطع غير مدفوعة قد يحصّل ثمنها مرة ثانية. يُوقف القرار والدفع حتى
     * تراجعه الإدارة وتُرحَّل سجلاته (database/04d).
     */
    private void assertLegacySettlementKnown(CarServiceRequest request, RequestReport latest) {
        if (request.isFinalPaid()
                && !paymentItemRepo.existsByRequest_IdAndStatus(request.getId(), PaymentItemStatus.PAID)
                && legacyFullPayment(latest) == null) {
            throw new ApiException(
                    "طلب مدفوع سابقًا بدون سجل دفع للقطع؛ يلزم مراجعة الإدارة قبل اعتماد القطع أو دفعها");
        }
    }

    // =========================================================
    // حالة القطع
    // =========================================================

    public record PartState(RequestPart part,
                            RequestPartDecision decisionRow,
                            PartDecision decision,
                            boolean carriedFromPayment,
                            PartPaymentStatus payment,
                            LocalDateTime paidAt) {
        public Integer key() {
            return RepairCycleService.paymentKey(part);
        }
    }

    public List<PartState> partStates(RequestReport report) {
        List<RequestPart> parts = new ArrayList<>(partRepo.findByReport_Id(report.getId()));
        parts.sort(Comparator.comparing(RequestPart::getId));
        Map<Integer, RequestPartDecision> decisions = decisionRepo.findByReport_Id(report.getId())
                .stream()
                .collect(Collectors.toMap(d -> d.getPart().getId(), Function.identity(), (a, b) -> b));

        List<Integer> keys = parts.stream().map(RepairCycleService::paymentKey).toList();
        Map<Integer, PaymentIntentPart> paid = keys.isEmpty() ? Map.of()
                : paymentItemRepo.findBySourcePartIdInAndStatus(keys, PaymentItemStatus.PAID).stream()
                .collect(Collectors.toMap(PaymentIntentPart::getSourcePartId, Function.identity(), (a, b) -> a));
        LocalDateTime now = org.example.tears.Model.TimeUtil.now(); // نفس توقيت إنشاء المحاولة (الرياض)
        Set<Integer> inProgress = keys.isEmpty() ? Set.of()
                : paymentItemRepo.findBySourcePartIdInAndStatus(keys, PaymentItemStatus.PENDING).stream()
                .filter(item -> RepairCycleService.isActive(item.getPaymentIntent(), now))
                .map(PaymentIntentPart::getSourcePartId)
                .collect(Collectors.toSet());
        PaymentIntent legacyPaid = legacyFullPayment(report);

        List<PartState> states = new ArrayList<>();
        for (RequestPart part : parts) {
            Integer key = RepairCycleService.paymentKey(part);
            RequestPartDecision row = decisions.get(part.getId());
            PartPaymentStatus payment;
            LocalDateTime paidAt = null;
            if (paid.containsKey(key)) {
                payment = PartPaymentStatus.PAID;
                paidAt = paid.get(key).getSettledAt();
            } else if (legacyPaid != null) {
                payment = PartPaymentStatus.PAID;
                paidAt = legacyPaid.getPaidAt();
            } else if (inProgress.contains(key)) {
                payment = PartPaymentStatus.PAYMENT_IN_PROGRESS;
            } else {
                payment = PartPaymentStatus.UNPAID;
            }
            PartDecision decision = row != null ? row.getDecision() : null;
            boolean carried = false;
            if (decision == null && payment == PartPaymentStatus.PAID) {
                // دُفعت في إصدار سابق (أو بالدفع الكامل القديم): الموافقة محفوظة ولا يُطلب قرار جديد
                decision = PartDecision.APPROVED;
                carried = true;
            }
            states.add(new PartState(part, row, decision, carried, payment, paidAt));
        }
        return states;
    }

    /**
     * دفع كامل للتقرير بالمسار القديم: محاولة FINAL_PAYMENT مدفوعة لهذا التقرير
     * لا تغطي أي صف من صفوف التقرير نفسه (بلا عناصر، أو عناصر الترحيل على قطع العمل فقط).
     */
    public PaymentIntent legacyFullPayment(RequestReport report) {
        for (PaymentIntent intent : paymentIntentRepo
                .findByReport_IdAndTypeOrderByCreatedAtDescIdDesc(report.getId(), PaymentIntentType.FINAL_PAYMENT)) {
            if (intent.getPaymentStatus() != PaymentStatus.PAID) {
                continue;
            }
            boolean coversReportRows = paymentItemRepo.findByPaymentIntent_Id(intent.getId()).stream()
                    .anyMatch(item -> item.getPart() != null && item.getPart().getReport() != null);
            if (!coversReportRows) {
                return intent;
            }
        }
        return null;
    }

    // =========================================================
    // الملخص والمبالغ
    // =========================================================

    public record GroupAmount(double subtotal, double discount, double vat, double total) {}

    /**
     * مبلغ مجموعة قطع تُدفع الآن بنفس حساب الخصم والضريبة الحالي.
     * خصم كوبون الطلب يُحسب تراكميًا: خصم(المدفوع سابقًا + الحالي) − خصم(المدفوع سابقًا)،
     * فلا يتكرر الخصم الثابت ولا يتجاوز الحد الأعلى عبر عدة دفعات.
     */
    public GroupAmount groupAmount(CarServiceRequest request, Collection<RequestPart> parts) {
        double alreadyPaid = paymentItemRepo.findByRequest_IdAndStatus(request.getId(), PaymentItemStatus.PAID)
                .stream().mapToDouble(i -> i.getLineAmount() == null ? 0 : i.getLineAmount()).sum();
        double now = parts.stream().mapToDouble(RepairCycleService::lineAmount).sum();
        double discountBefore = cycleService.totalsForSubtotal(request, alreadyPaid).discount();
        double discountAfter = cycleService.totalsForSubtotal(request, alreadyPaid + now).discount();
        double discount = Math.min(Math.max(0, discountAfter - discountBefore), now);
        double afterDiscount = Math.max(0, now - discount);
        double vat = afterDiscount * RepairCycleService.VAT_RATE;
        return new GroupAmount(RepairCycleService.round(now), RepairCycleService.round(discount),
                RepairCycleService.round(vat), RepairCycleService.round(afterDiscount + vat));
    }

    public double paidTotal(Integer requestId) {
        return paymentIntentRepo.findAllForRequest(requestId).stream()
                .filter(i -> i.getType() == PaymentIntentType.FINAL_PAYMENT
                        && i.getPaymentStatus() == PaymentStatus.PAID)
                .mapToDouble(i -> i.getInitialPaymentAmount() == null ? 0 : i.getInitialPaymentAmount())
                .sum();
    }

    public static ReportDecisionStatus decisionStatus(List<PartState> states) {
        long approved = states.stream().filter(s -> s.decision() == PartDecision.APPROVED).count();
        long rejected = states.stream().filter(s -> s.decision() == PartDecision.REJECTED).count();
        long pending = states.size() - approved - rejected;
        if (states.isEmpty() || pending == states.size()) return ReportDecisionStatus.AWAITING_DECISION;
        if (pending > 0) return ReportDecisionStatus.PARTIALLY_DECIDED;
        if (rejected == 0) return ReportDecisionStatus.ALL_APPROVED;
        if (approved == 0) return ReportDecisionStatus.ALL_REJECTED;
        return ReportDecisionStatus.MIXED;
    }

    /** جاهز للإصلاح: كل القطع مقرَّرة، المعتمدة كلها مدفوعة، ولا دفع قائم، وقطعة مدفوعة واحدة على الأقل. */
    public static boolean readyForRepair(List<PartState> states) {
        boolean anyPaid = states.stream().anyMatch(s -> s.payment() == PartPaymentStatus.PAID);
        boolean allDecided = states.stream().allMatch(s -> s.decision() != null);
        boolean approvedAllPaid = states.stream()
                .filter(s -> s.decision() == PartDecision.APPROVED)
                .allMatch(s -> s.payment() == PartPaymentStatus.PAID);
        return anyPaid && allDecided && approvedAllPaid;
    }

    /** يحدّث سجل موافقة الإصدار (ملخص فقط): true=اكتمل (المعتمد مدفوع)، false=رُفض الكل، null=غير مكتمل. */
    public void refreshReportApproval(RequestReport report) {
        RequestApproval approval = approvalRepo.findByReport_Id(report.getId()).orElse(null);
        if (approval == null) {
            return;
        }
        List<PartState> states = partStates(report);
        Boolean value = null;
        ReportDecisionStatus status = decisionStatus(states);
        if (status == ReportDecisionStatus.ALL_REJECTED) {
            value = false;
        } else if (readyForRepair(states)) {
            value = true;
        }
        if (!Objects.equals(value, approval.getApproved())) {
            approval.setApproved(value);
            approval.setDecisionAt(value == null ? null : LocalDateTime.now());
            approvalRepo.save(approval);
        }
    }

    // =========================================================
    // اختيار القطع القابلة للدفع وإنشاء عناصر المحاولة
    // =========================================================

    public record Payable(RequestReport report, List<PartState> parts, GroupAmount amount,
                          PaymentIntent reusableIntent) {
        public List<RequestPart> rows() {
            return parts.stream().map(PartState::part).toList();
        }
    }

    /**
     * القطع المعتمدة غير المدفوعة في الإصدار الحالي. المرفوضة وغير المقرَّرة لا تدخل.
     * إن وُجدت محاولة دفع قائمة لنفس القطع وبنفس الكوبون تُعاد (منع تكرار المحاولات عند إعادة الطلب).
     */
    public Payable selectPayable(CarServiceRequest request, String couponCode) {
        RequestReport report = currentDecidableReport(request);
        expireStaleIntents(request.getId());
        List<PartState> states = partStates(report);
        List<PartState> candidates = states.stream()
                .filter(s -> s.decision() == PartDecision.APPROVED && s.payment() != PartPaymentStatus.PAID)
                .toList();
        if (candidates.isEmpty()) {
            throw new ApiException("لا توجد قطع معتمدة غير مدفوعة للدفع");
        }
        PaymentIntent reusable = null;
        if (candidates.stream().anyMatch(s -> s.payment() == PartPaymentStatus.PAYMENT_IN_PROGRESS)) {
            Set<Integer> wanted = candidates.stream().map(PartState::key).collect(Collectors.toSet());
            reusable = activeIntents(request.getId()).stream()
                    .filter(intent -> keysOf(intent).equals(wanted)
                            && Objects.equals(intent.getCouponCode(), couponCode))
                    .findFirst()
                    .orElseThrow(() -> new ApiException(
                            "توجد عملية دفع قائمة لبعض القطع؛ أكملها أو انتظر انتهاء صلاحيتها ثم أعد المحاولة"));
        } else if (!activeIntents(request.getId()).isEmpty()) {
            throw new ApiException("توجد عملية دفع قائمة؛ أكملها أو انتظر انتهاء صلاحيتها ثم أعد المحاولة");
        }
        GroupAmount amount = groupAmount(request,
                candidates.stream().map(PartState::part).toList());
        return new Payable(report, candidates, amount, reusable);
    }

    /** للمعاينة فقط: نفس اختيار القطع والمبلغ دون فحص المحاولات القائمة ودون أي كتابة. */
    public Payable previewPayable(CarServiceRequest request) {
        RequestReport report = currentDecidableReport(request);
        List<PartState> candidates = partStates(report).stream()
                .filter(s -> s.decision() == PartDecision.APPROVED && s.payment() != PartPaymentStatus.PAID)
                .toList();
        if (candidates.isEmpty()) {
            throw new ApiException("لا توجد قطع معتمدة غير مدفوعة للدفع");
        }
        return new Payable(report, candidates,
                groupAmount(request, candidates.stream().map(PartState::part).toList()), null);
    }

    public void attachItems(PaymentIntent intent, CarServiceRequest request, Payable payable) {
        LocalDateTime now = LocalDateTime.now();
        for (PartState state : payable.parts()) {
            PaymentIntentPart item = new PaymentIntentPart();
            item.setPaymentIntent(intent);
            item.setRequest(request);
            item.setReport(payable.report());
            item.setPart(state.part());
            item.setSourcePartId(state.key());
            item.setPricingCycle(payable.report().getPricingCycle());
            item.setDecision(state.decisionRow());
            item.setLineAmount(RepairCycleService.lineAmount(state.part()));
            item.setStatus(PaymentItemStatus.PENDING);
            item.setCreatedAt(now);
            paymentItemRepo.save(item);
        }
    }

    public boolean isPartPayment(PaymentIntent intent) {
        return intent.getId() != null && paymentItemRepo.existsByPaymentIntent_Id(intent.getId());
    }

    private List<PaymentIntent> activeIntents(Integer requestId) {
        LocalDateTime now = org.example.tears.Model.TimeUtil.now(); // نفس توقيت إنشاء المحاولة (الرياض)
        return paymentItemRepo.findByRequest_IdAndStatus(requestId, PaymentItemStatus.PENDING).stream()
                .map(PaymentIntentPart::getPaymentIntent)
                .filter(intent -> RepairCycleService.isActive(intent, now))
                .collect(Collectors.toMap(PaymentIntent::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new))
                .values().stream().toList();
    }

    private Set<Integer> keysOf(PaymentIntent intent) {
        return paymentItemRepo.findByPaymentIntent_Id(intent.getId()).stream()
                .map(PaymentIntentPart::getSourcePartId)
                .collect(Collectors.toSet());
    }

    /** محاولات منتهية الصلاحية لم تُؤكد: تُعلَّم EXPIRED (المحاولة المنتهية لا تُكمَل أبدًا؛ سداد متأخر يُعلَّم للمراجعة). */
    public void expireStaleIntents(Integer requestId) {
        LocalDateTime now = org.example.tears.Model.TimeUtil.now(); // نفس توقيت إنشاء المحاولة (الرياض)
        Map<Integer, List<PaymentIntentPart>> pending = paymentItemRepo
                .findByRequest_IdAndStatus(requestId, PaymentItemStatus.PENDING).stream()
                .filter(item -> item.getPaymentIntent() != null)
                .collect(Collectors.groupingBy(item -> item.getPaymentIntent().getId()));
        pending.forEach((intentId, items) -> {
            PaymentIntent intent = items.get(0).getPaymentIntent();
            if (RepairCycleService.isActive(intent, now) || intent.getPaymentStatus() == PaymentStatus.PAID) {
                return;
            }
            PaymentItemStatus itemStatus = intent.getPaymentStatus() == PaymentStatus.FAILED
                    ? PaymentItemStatus.FAILED : PaymentItemStatus.EXPIRED;
            if (intent.getPaymentStatus() == PaymentStatus.INITIATED
                    || intent.getPaymentStatus() == PaymentStatus.PENDING) {
                intent.setPaymentStatus(PaymentStatus.EXPIRED);
                paymentIntentRepo.save(intent);
            }
            items.forEach(item -> {
                item.setStatus(itemStatus);
                paymentItemRepo.save(item);
            });
        });
    }

    // =========================================================
    // تأكيد السداد / الفشل
    // =========================================================

    public record SettleResult(int paidParts, int duplicateParts, Collection<RequestReport> reports) {}

    /**
     * يُستدعى فقط بعد تحقق مصدر موثوق (Moyasar أو خصم المحفظة) وداخل معاملة تقفل محاولة الدفع.
     * كل قطعة تُعتمد مدفوعة مرة واحدة فقط (settled_part_id فريد)؛ سداد مكرر يُعلَّم DUPLICATE للاسترداد.
     */
    public SettleResult settle(PaymentIntent intent, CarServiceRequest request) {
        LocalDateTime now = LocalDateTime.now();
        int paid = 0;
        int duplicates = 0;
        Map<Integer, RequestReport> reports = new LinkedHashMap<>();
        for (PaymentIntentPart item : paymentItemRepo.findByPaymentIntent_Id(intent.getId())) {
            reports.putIfAbsent(item.getReport().getId(), item.getReport());
            if (item.getStatus() == PaymentItemStatus.PAID || item.getStatus() == PaymentItemStatus.DUPLICATE) {
                continue;
            }
            if (paymentItemRepo.existsBySettledPartId(item.getSourcePartId())) {
                item.setStatus(PaymentItemStatus.DUPLICATE);
                paymentItemRepo.save(item);
                duplicates++;
                continue;
            }
            item.setStatus(PaymentItemStatus.PAID);
            item.setSettledPartId(item.getSourcePartId());
            item.setSettledAt(now);
            paymentItemRepo.saveAndFlush(item);
            paid++;
            cycleService.recordPartChange(request, item.getSourcePartId(), PartChangeAction.PAID,
                    null, "PAYMENT",
                    "paymentStatus=UNPAID",
                    "paymentStatus=PAID; paymentIntentId=" + intent.getId()
                            + "; reportId=" + item.getReport().getId()
                            + "; reportPartId=" + item.getPart().getId()
                            + "; lineAmount=" + item.getLineAmount());
        }
        reports.values().forEach(this::refreshReportApproval);
        return new SettleResult(paid, duplicates, reports.values());
    }

    /**
     * فشل/إلغاء/انتهاء محاولة مؤكَّد من المصدر. معاملة مستقلة حتى يبقى الأثر محفوظًا
     * حتى لو أعاد المستدعي خطأ للعميل. لا يمس محاولة مدفوعة.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markIntentFailed(Integer intentId, PaymentStatus status) {
        PaymentIntent intent = paymentIntentRepo.findByIdForUpdate(intentId).orElse(null);
        if (intent == null || intent.getPaymentStatus() == PaymentStatus.PAID) {
            return;
        }
        PaymentStatus target = status == PaymentStatus.EXPIRED ? PaymentStatus.EXPIRED : PaymentStatus.FAILED;
        intent.setPaymentStatus(target);
        paymentIntentRepo.save(intent);
        for (PaymentIntentPart item : paymentItemRepo.findByPaymentIntent_Id(intentId)) {
            if (item.getStatus() == PaymentItemStatus.PENDING) {
                item.setStatus(target == PaymentStatus.EXPIRED ? PaymentItemStatus.EXPIRED : PaymentItemStatus.FAILED);
                paymentItemRepo.save(item);
            }
        }
    }

    /** علامة سداد ناجح لدى Moyasar وصل بعد انتهاء المحاولة (يحتاج مراجعة أو استرداد يدوي). */
    public static final String PAID_AFTER_EXPIRY = "PAID_AFTER_EXPIRY_REVIEW:";

    /**
     * قرار تجاري: المحاولة المنتهية لا تُكمَل حتى لو أكد Moyasar نجاح الدفع لاحقًا.
     * تبقى EXPIRED (والقطع غير مدفوعة)، ويُحفظ مرجع الدفعة الناجحة للمراجعة/الاسترداد،
     * دون تأكيد الطلب ودون خصم أو تسجيل كوبون. معاملة مستقلة لأن المستدعي يعيد خطأ للعميل.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markPaidAfterExpiry(Integer intentId, String paymentId) {
        PaymentIntent intent = paymentIntentRepo.findByIdForUpdate(intentId).orElse(null);
        if (intent == null || intent.getPaymentStatus() == PaymentStatus.PAID) {
            return;
        }
        intent.setPaymentStatus(PaymentStatus.EXPIRED);
        if (paymentId != null && !paymentId.isBlank()) {
            intent.setPricingMessage(PAID_AFTER_EXPIRY + paymentId);
            org.slf4j.LoggerFactory.getLogger(PartPaymentService.class).warn(
                    "Payment {} succeeded after attempt {} expired; not confirmed, needs review/refund",
                    paymentId, intentId);
        }
        paymentIntentRepo.save(intent);
        for (PaymentIntentPart item : paymentItemRepo.findByPaymentIntent_Id(intentId)) {
            if (item.getStatus() == PaymentItemStatus.PENDING) {
                item.setStatus(PaymentItemStatus.EXPIRED);
                paymentItemRepo.save(item);
            }
        }
    }
}
