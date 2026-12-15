package org.example.tears.Service;

import org.example.tears.Enums.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;


@Service
    @RequiredArgsConstructor
    public class RequestApprovalService {

        private final RequestApprovalRepository approvalRepo;
        private final RequestPartRepository partRepo;
        private final CarServiceRequestRepository requestRepo;
        private final RequestReportRepository reportRepo;
        private final NotificationService notificationService;
    private final RequestPricingService requestPricingService;
    private final LocationRepository locationRepository;
    private final SocketService socketService;
    private final RequestMapper requestMapper;
    private final WarrantyRepository warrantyRepo;
    private final CarServiceRequestService carServiceRequestService;
    private final WarrantyService warrantyService;
    private final AppointmentService appointmentService;
    private final RequestNoteRepository noteRepo;
    private final RequestQueryService requestQueryService;
        private final RequestStatusHistoryRepository statusHistoryRepo;
        private final PaymentIntentRepository paymentIntentRepo;
    private final PartApprovalService partApprovalService;


    public ResponseEntity<byte[]> downloadCustomerReport(
            Integer requestId,
            Customer customer
    ) throws Exception {

        CarServiceRequest request =
                requestRepo.findById(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        if (!request.getCustomer().getId().equals(customer.getId())) {
            throw new ApiException("غير مصرح لك");
        }

        RequestReport report =
                customerVisibleLatestReport(requestId)
                        .orElseThrow(() ->
                                new ApiException("لا يوجد تقرير"));

        return requestPricingService.generatePdf(report);
    }

    public ResponseEntity<byte[]> downloadCustomerReportByReportId(
            Integer reportId,
            Customer customer
    ) throws Exception {
        RequestReport report = reportRepo.findById(reportId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        assertReportOwner(report, customer);
        return requestPricingService.generatePdf(report);
    }

    @Transactional(readOnly = true)
    public List<EmployeeReportCardDto> getAdminRequestReports(Integer requestId) {
        requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        return reportRepo.findByRequest_IdOrderByCreatedAtAsc(requestId).stream()
                .map(report -> {
                    RequestApproval approval = approvalRepo.findByReport_Id(report.getId()).orElse(null);
                    EmployeeReportCardDto card = new EmployeeReportCardDto();
                    card.setReportId(report.getId());
                    card.setReportName(reportName(report));
                    card.setReportNumber(report.getReportNumber());
                    card.setVersion(report.getVersion());
                    card.setVersionType(report.getVersionType());
                    card.setStatus(mapStatus(approval).name());
                    card.setCreatedAt(report.getCreatedAt());
                    card.setLatest(report.getLatest());
                    card.setSent(report.isSent());
                    card.setPreviewUrl(adminReportUrl(requestId, report.getId(), "preview"));
                    card.setFileUrl(adminReportUrl(requestId, report.getId(), "download"));
                    return card;
                }).toList();
    }

    @Transactional(readOnly = true)
    public ReportPreviewDto getAdminReportPreview(Integer requestId, Integer reportId) {
        RequestReport report = getAdminReportForRequest(requestId, reportId);
        ReportPreviewDto preview = buildReportPreview(report, report.getRequest());
        preview.setFileUrl(adminReportUrl(requestId, reportId, "download"));
        return preview;
    }

    public ResponseEntity<byte[]> downloadAdminReport(Integer requestId, Integer reportId)
            throws Exception {
        return requestPricingService.generatePdf(getAdminReportForRequest(requestId, reportId));
    }

    private RequestReport getAdminReportForRequest(Integer requestId, Integer reportId) {
        requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        RequestReport report = reportRepo.findById(reportId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        if (report.getRequest() == null || !requestId.equals(report.getRequest().getId())) {
            throw new ApiException("التقرير لا يتبع هذا الطلب", 404);
        }
        return report;
    }

    private String adminReportUrl(Integer requestId, Integer reportId, String action) {
        return "/api/v1/tears/admin/requests/" + requestId
                + "/reports/" + reportId + "/" + action;
    }

    @Transactional(readOnly = true)
    public ReportPreviewDto getReport(
            Integer requestId,
            Customer customer
    ) {

        CarServiceRequest request =
                requestRepo.findById(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        if (!request.getCustomer().getId().equals(customer.getId())) {
            throw new ApiException("غير مصرح لك");
        }

        RequestReport report =
                customerVisibleLatestReport(requestId)
                        .orElseThrow(() ->
                                new ApiException("التقرير غير موجود"));

        return buildReportPreview(report, request);
    }

    @Transactional(readOnly = true)
    public ReportPreviewDto getReportByReportId(Integer reportId, Customer customer) {
        RequestReport report = reportRepo.findById(reportId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        CarServiceRequest request = report.getRequest();
        assertReportOwner(report, customer);
        return buildReportPreview(report, request);
    }

    private ReportPreviewDto buildReportPreview(RequestReport report, CarServiceRequest request) {
        List<RequestPart> parts =
                partRepo.findByReport_Id(report.getId());

        ReportPreviewDto dto = new ReportPreviewDto();

        dto.setRequestId(request.getId());
        dto.setReportId(report.getId());
        dto.setReportName(reportName(report));
        dto.setReportNumber(report.getReportNumber());
        dto.setVersion(report.getVersion());
        dto.setVersionType(report.getVersionType());
        dto.setReportDate(report.getCreatedAt());
        dto.setFileUrl(reportFileUrl(report.getId()));
        dto.setOrderNumber(request.getOrderNumber());
        dto.setProblemDescription(request.getProblemDescription());

        if (request.getServiceOption() != null) {
            dto.setServiceType(
                    request.getServiceOption().name()
            );
        }

        // ==========================================
        // Customer Approval
        // ==========================================

        RequestApproval approval =
                approvalRepo.findByReport_Id(report.getId())
                        .orElse(null);

        if (approval != null) {
            dto.setCustomerApproved(
                    approval.getApproved()
            );
            dto.setReportStatus(mapStatus(approval));
        } else {
            dto.setReportStatus(CustomerReportStatus.UNKNOWN);
        }

        // ==========================================
        // Parts
        // ==========================================

        List<CustomerReportPartDto> list =
                new ArrayList<>();

        int totalPartsPrice = 0;
        int totalLabor = 0;

        for (RequestPart part : parts) {

            CustomerReportPartDto p =
                    new CustomerReportPartDto();

            p.setPartId(part.getId());
            p.setName(part.getName());
            p.setType(part.getType());
            p.setQuantity(part.getQuantity());
            p.setFinalPrice(part.getFinalPrice());
            p.setLaborCost(part.getLaborCost());

            int partPrice =
                    part.getFinalPrice() == null
                            ? 0
                            : part.getFinalPrice();

            int quantity =
                    part.getQuantity() == null
                            ? 0
                            : part.getQuantity();

            int labor = LaborCostPolicy.laborTotal(part);

            int partsCost =
                    partPrice * quantity;

            double total =
                    partsCost + labor;

            p.setTotal(total);

            totalPartsPrice += partsCost;
            totalLabor += labor;

            list.add(p);
        }

        // ==========================================
        // Financial Calculation
        // ==========================================

        double subtotal =
                totalPartsPrice + totalLabor;

        double discount =
                request.getDiscount() == null
                        ? 0
                        : request.getDiscount();

        discount =
                Math.min(
                        discount,
                        subtotal
                );

        double afterDiscount =
                Math.max(
                        subtotal - discount,
                        0
                );

        double vat =
                afterDiscount * 0.15;

        double grandTotal =
                afterDiscount + vat;

        // ==========================================
        // DTO
        // ==========================================

        // قرار كل قطعة وحالة سدادها + ملخص الموافقات (للتقارير المرئية للعميل)
        if (RepairCycleService.isVisibleToCustomer(report)) {
            PartApprovalReportDto approvalView = partApprovalService.toReportDto(request, report);
            Map<Integer, PartApprovalItemDto> byPart = approvalView == null || approvalView.getParts() == null
                    ? Map.of()
                    : approvalView.getParts().stream()
                    .collect(Collectors.toMap(PartApprovalItemDto::getPartId, Function.identity(), (a, b) -> a));
            for (CustomerReportPartDto p : list) {
                PartApprovalItemDto item = byPart.get(p.getPartId());
                if (item != null) {
                    p.setSourcePartId(item.getSourcePartId());
                    p.setDecision(item.getDecision());
                    p.setPaymentStatus(item.getPaymentStatus());
                    p.setDecisionRequired(item.getDecisionRequired());
                    p.setCanChangeDecision(item.getCanChangeDecision());
                }
            }
            dto.setApprovalSummary(approvalView == null ? null : approvalView.getSummary());
        }

        dto.setParts(list);

        dto.setTotalPartsPrice(
                totalPartsPrice
        );

        dto.setTotalLabor(
                totalLabor
        );

        dto.setDiscount(
                discount
        );

        dto.setVatAmount(
                vat
        );

        dto.setSubtotal(
                subtotal
        );

        dto.setAfterDiscount(
                afterDiscount
        );

        dto.setGrandTotal(
                grandTotal
        );

        return dto;
    }

    @Transactional(readOnly = true)
    public List<CustomerReportCardDto> getCustomerReports(
            Customer customer,
            ReportApprovalFilter status
    ) {

        List<RequestReport> reports = reportRepo
                .findByRequest_Customer_IdOrderByCreatedAtAsc(customer.getId())
                .stream()
                .filter(RepairCycleService::isVisibleToCustomer)
                .toList();
        if (reports.isEmpty()) return List.of();

        Map<Integer, RequestApproval> approvalsByReport = approvalRepo
                .findByReport_IdIn(reports.stream().map(RequestReport::getId).toList())
                .stream()
                .collect(Collectors.toMap(a -> a.getReport().getId(), Function.identity()));

        return reports.stream()
                .map(report -> toReportCard(report, approvalsByReport.get(report.getId())))
                .filter(card -> status == ReportApprovalFilter.ALL
                        || card.getReportStatus().name().equals(status.name()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CustomerRequestTimelineItemDto> getCustomerRequestTimeline(
            Integer requestId,
            Customer customer
    ) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        if (customer == null || request.getCustomer() == null
                || !request.getCustomer().getId().equals(customer.getId())) {
            throw new ApiException("غير مصرح لك");
        }

        List<CustomerRequestTimelineItemDto> items = new ArrayList<>();
        List<RequestReport> reports = reportRepo.findByRequest_IdOrderByCreatedAtAsc(requestId);
        Map<Integer, RequestApproval> approvals = new HashMap<>();
        if (!reports.isEmpty()) {
            approvalRepo.findByReport_IdIn(reports.stream().map(RequestReport::getId).toList())
                    .forEach(a -> approvals.put(a.getReport().getId(), a));
        }

        for (RequestReport report : reports) {
            RequestApproval approval = approvals.get(report.getId());
            CustomerReportStatus reportStatus = mapStatus(approval);
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("REPORT");
            item.setTitle(reportName(report));
            item.setStatus(reportStatus.name());
            item.setDate(report.getCreatedAt());
            item.setCompleted(approval != null && approval.getApproved() != null);
            item.setCurrent(approval != null
                    && Boolean.TRUE.equals(report.getLatest())
                    && reportStatus == CustomerReportStatus.PENDING);
            item.setReportId(report.getId());
            item.setReportName(reportName(report));
            item.setReportNumber(report.getReportNumber());
            item.setVersion(report.getVersion());
            item.setVersionType(report.getVersionType());
            item.setFileUrl(reportFileUrl(report.getId()));
            items.add(item);
        }

        List<RequestStatusHistory> history = statusHistoryRepo
                .findByRequest_IdOrderByChangedAtAsc(requestId);
        for (int i = 0; i < history.size(); i++) {
            RequestStatusHistory record = history.get(i);
            boolean current = i == history.size() - 1
                    && record.getStaffStatus() == request.getStaffStatus();
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("ACTION");
            item.setTitle(actionName(record.getStaffStatus()));
            item.setStatus(current ? "IN_PROGRESS"
                    : record.getStaffStatus() == null ? "UNKNOWN" : "COMPLETED");
            item.setDate(record.getChangedAt());
            item.setCompleted(!current);
            item.setCurrent(current);
            items.add(item);
        }

        List<PaymentIntent> paymentIntents = paymentIntentRepo.findAllForRequest(requestId);
        LocalDateTime timelineNow = LocalDateTime.now();
        paymentIntents.forEach(intent -> {
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("PAYMENT");
            item.setTitle(intent.getType() == PaymentIntentType.FINAL_PAYMENT
                    ? "دفعة التقرير" : "الدفعة الأولية");
            item.setStatus(intent.getPaymentStatus() == null ? "UNKNOWN" : intent.getPaymentStatus().name());
            item.setDate(intent.getPaidAt() != null ? intent.getPaidAt() : intent.getCreatedAt());
            item.setCompleted(intent.getPaymentStatus() == PaymentStatus.PAID);
            // محاولة مهجورة انتهت صلاحيتها (مثل INITIATED قديمة) لا تُعرض كعملية دفع جارية
            item.setCurrent(RepairCycleService.isActive(intent, timelineNow));
            if (intent.getReport() != null) {
                RequestReport report = intent.getReport();
                item.setReportId(report.getId());
                item.setReportName(reportName(report));
                item.setReportNumber(report.getReportNumber());
                item.setVersion(report.getVersion());
                item.setVersionType(report.getVersionType());
                item.setFileUrl(reportFileUrl(report.getId()));
            }
            items.add(item);
        });

        boolean hasInitialPaymentRecord = paymentIntents.stream()
                .anyMatch(intent -> intent.getType() == PaymentIntentType.REQUEST);
        if (!hasInitialPaymentRecord && request.isInitialPaid()) {
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("PAYMENT");
            item.setTitle("الدفعة الأولية");
            item.setStatus(PaymentStatus.PAID.name());
            item.setDate(request.getCreatedAt());
            item.setCompleted(true);
            item.setCurrent(false);
            items.add(item);
        }

        // دفعة التقرير مسجلة فقط إن وُجدت محاولة FINAL_PAYMENT مدفوعة؛ محاولة غير مكتملة لا تكفي
        boolean hasPaidFinalIntent = paymentIntents.stream()
                .anyMatch(intent -> intent.getType() == PaymentIntentType.FINAL_PAYMENT
                        && intent.getPaymentStatus() == PaymentStatus.PAID);
        // سداد قديم من المحفظة بلا محاولة دفع (مُرحَّل بـ 04d): عنصر لكل حركة بتاريخها وتقريرها
        List<PartPaymentHistoryDto> walletSettlements = hasPaidFinalIntent ? List.of()
                : partApprovalService.paymentHistory(requestId).stream()
                .filter(row -> row.getPaymentIntentId() == null
                        && row.getStatus() == PaymentStatus.PAID)
                .toList();
        for (PartPaymentHistoryDto row : walletSettlements) {
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("PAYMENT");
            item.setTitle("دفعة التقرير");
            item.setStatus(PaymentStatus.PAID.name());
            item.setDate(row.getPaidAt());
            item.setCompleted(true);
            item.setCurrent(false);
            if (row.getReportId() != null) {
                reportRepo.findById(row.getReportId()).ifPresent(report -> {
                    item.setReportId(report.getId());
                    item.setReportName(reportName(report));
                    item.setReportNumber(report.getReportNumber());
                    item.setVersion(report.getVersion());
                    item.setVersionType(report.getVersionType());
                    item.setFileUrl(reportFileUrl(report.getId()));
                });
            }
            items.add(item);
        }
        if (!hasPaidFinalIntent && walletSettlements.isEmpty() && request.isFinalPaid()) {
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("PAYMENT");
            item.setTitle("دفعة التقرير");
            item.setStatus(PaymentStatus.PAID.name());
            item.setDate(request.getLastUpdated());
            item.setCompleted(true);
            item.setCurrent(false);
            items.add(item);
        }

        if (request.getPartsRegisteredAt() != null && history.stream()
                .noneMatch(h -> h.getStaffStatus() == StaffRequestStatus.PARTS_REGISTERING)) {
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("ACTION");
            item.setTitle("تسجيل القطع المطلوبة");
            item.setStatus("COMPLETED");
            item.setDate(request.getPartsRegisteredAt());
            item.setCompleted(true);
            item.setCurrent(request.getStaffStatus() == StaffRequestStatus.PARTS_REGISTERING);
            items.add(item);
        }

        noteRepo.findByRequestIdOrderByCreatedAtAsc(requestId).forEach(note -> {
            CustomerRequestTimelineItemDto item = new CustomerRequestTimelineItemDto();
            item.setItemType("NOTE");
            item.setTitle(note.getType() == RequestNoteType.CUSTOMER
                    ? "ملاحظة العميل" : "ملاحظة على الطلب");
            item.setDescription(note.getNote());
            item.setStatus("COMPLETED");
            item.setDate(note.getCreatedAt());
            item.setCompleted(true);
            item.setCurrent(false);
            items.add(item);
        });

        items.sort(Comparator.comparing(CustomerRequestTimelineItemDto::getDate,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return items;
    }

    private CustomerReportCardDto toReportCard(RequestReport report, RequestApproval approval) {
        CarServiceRequest request = report.getRequest();
        CustomerReportCardDto dto = new CustomerReportCardDto();
        dto.setRequestId(request.getId());
        dto.setReportId(report.getId());
        dto.setReportName(reportName(report));
        dto.setReportNumber(report.getReportNumber());
        dto.setVersion(report.getVersion());
        dto.setVersionType(report.getVersionType());
        dto.setFileUrl(reportFileUrl(report.getId()));
        dto.setOrderNumber(request.getOrderNumber());
        dto.setServiceType(request.getServiceOption() == null ? null : request.getServiceOption().name());
        dto.setReportStatus(mapStatus(approval));
        dto.setRequestState(RequestState.valueOf(requestMapper.mapRequestState(request)));
        dto.setReportDate(report.getCreatedAt());
        return dto;
    }

    private String reportName(RequestReport report) {
        String baseName;
        if (report.getVersionType() == ReportVersionType.PRICING) {
            baseName = "تقرير التسعير";
        } else if (report.getVersionType() == ReportVersionType.CUSTOMER_MODIFICATION) {
            baseName = "التقرير المعدل";
        } else {
            baseName = "تقرير الصيانة";
        }
        return report.getVersion() == null ? baseName : baseName + " - الإصدار " + report.getVersion();
    }

    private String reportFileUrl(Integer reportId) {
        return "/api/v1/tears/customer/requests/reports/" + reportId + "/download";
    }

    // آخر تقرير مرئي للعميل (المرسل، أو القديم قبل دورات التسعير)
    private java.util.Optional<RequestReport> customerVisibleLatestReport(Integer requestId) {
        return reportRepo.findByRequest_IdAndLatestTrue(requestId)
                .filter(RepairCycleService::isVisibleToCustomer)
                .or(() -> reportRepo.findTopByRequest_IdAndSentTrueOrderByVersionDesc(requestId));
    }

    private void assertReportOwner(RequestReport report, Customer customer) {
        if (!RepairCycleService.isVisibleToCustomer(report)) {
            throw new ApiException("التقرير غير موجود");
        }
        if (report.getRequest() == null || report.getRequest().getCustomer() == null
                || customer == null
                || !report.getRequest().getCustomer().getId().equals(customer.getId())) {
            throw new ApiException("غير مصرح لك");
        }
    }

    private String actionName(StaffRequestStatus status) {
        if (status == null) return "إجراء الطلب";
        return switch (status) {
            case NEW -> "إنشاء الطلب";
            case RECEIVED -> "تم استلام السيارة";
            case INSPECTION_IN_PROGRESS -> "جاري الفحص";
            case TESTING -> "قيد التجربة";
            case PARTS_REGISTERING -> "تسجيل القطع المطلوبة";
            case PRICING -> "جاري التسعير";
            case REPORT_WRITING -> "إرفاق التقرير";
            case PURCHASING -> "جاري شراء القطع";
            case REPAIRING -> "جاري الإصلاح";
            case DELIVERY_IN_PROGRESS -> "جاهز للتسليم";
            case DELIVERED -> "تم التسليم";
            default -> status.name();
        };
    }

    private CustomerReportStatus mapStatus(RequestApproval approval) {

        if (approval == null) {
            return CustomerReportStatus.UNKNOWN;
        }

        if (approval.getApproved() == null) {
            return CustomerReportStatus.PENDING;
        }

        return approval.getApproved()
                ? CustomerReportStatus.APPROVED
                : CustomerReportStatus.REJECTED;
    }

    /**
     * رفض التقرير (المسار القائم PUT /{requestId}/reject): يُرفض كل ما لم يُقرَّر من القطع غير المدفوعة
     * في الإصدار الحالي، مع حفظ ملاحظة العميل. لا ينهي الطلب ولا ينقله للتسليم.
     */
    @Transactional
    public void reject(
            Integer requestId,
            RejectReportDto dto,
            Customer customer
    ) {
        partApprovalService.rejectRemaining(requestId,
                dto == null ? null : dto.getCustomerNote(), customer);
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        socketService.send("/topic/report/" + requestId, getReport(requestId, customer));
        if (request.getAssignedTechnician() != null && request.getAssignedTechnician().getUser() != null) {
            notificationService.sendForRequest(
                    request.getAssignedTechnician().getUser(),
                    NotificationType.QUOTATION_UPDATED,
                    NotificationCategory.QUOTATION,
                    request,
                    "تم رفض تقرير التسعير",
                    "رفض العميل القطع غير المقرَّرة في تقرير الطلب #" + request.getOrderNumber(),
                    "Pricing report rejected",
                    "The customer rejected the undecided parts in the report of request #"
                            + request.getOrderNumber(),
                    null
            );
        }
    }

    /**
     * طلب تعديل (المسار القائم PUT /{requestId}/modify) — أُعيد بناؤه على دورات التسعير والتقارير:
     * العميل لا ينشئ إصدارًا ولا يحسب أسعارًا؛ تُسجَّل قراراته لكل قطعة وطلب تعديل الكميات لموظف الصيانة.
     */
    @Transactional
    public void requestModification(
            Integer requestId,
            CustomerModifyReportDto dto,
            Customer customer
    ) {
        partApprovalService.requestModification(requestId, dto, customer);
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        socketService.send("/topic/report/" + requestId, getReport(requestId, customer));
        socketService.send("/topic/request/" + requestId, carServiceRequestService.toDetailsDto(request));
    }



    @Transactional
    public void chooseDelivery(
            Integer requestId,
            DeliveryRequestDto dto,
            Customer customer
    ) {

        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        if (request.getCustomer() == null
                || !request.getCustomer().getId().equals(customer.getId())) {
            throw new ApiException("غير مصرح لك");
        }

        WarrantyRequest warranty = warrantyRepo.findByRequestId(requestId)
                .orElse(null);

        boolean isWarrantyReceiving =
                warranty != null
                        && warranty.getStatus() == WarrantyStatus.APPROVED;

        boolean isWarrantyDelivery =
                warranty != null
                        && warranty.getStatus() == WarrantyStatus.DELIVERY_IN_PROGRESS;

        // ==========================================
        // WARRANTY RECEIVING
        // ==========================================
        if (isWarrantyReceiving) {

            appointmentService.validateAppointment(
                    dto.getDeliveryDate(),
                    dto.getDeliveryTime()
            );

            if (warranty.getReceivingDate() != null) {
                throw new ApiException(
                        "تم اختيار موعد استلام السيارة مسبقاً"
                );
            }

            Location location = locationRepository.findById(dto.getLocationId())
                    .orElseThrow(() -> new ApiException("الموقع غير موجود"));

            warranty.setReceivingLocation(location);
            warranty.setReceivingDate(dto.getDeliveryDate());
            warranty.setReceivingTime(dto.getDeliveryTime());
            warranty.setUpdatedAt(LocalDateTime.now());

            warrantyRepo.save(warranty);

            socketService.send(
                    "/topic/warranty/" + customer.getUser().getId(),
                    warrantyService.toWarrantyResponseDto(warranty)
            );

            socketService.send(
                    "/topic/warranty-details/" + warranty.getId(),
                    warrantyService.toWarrantyDetailsDto(warranty)
            );

            socketService.send(
                    "/topic/availability",
                    appointmentService.getAllAvailability()
            );

            socketService.send(
                    "/topic/current-orders/" + customer.getUser().getId(),
                    carServiceRequestService.toCurrentDto(request)
            );

            // Employee notifications for warranty receiving
            Employee assignedTechnician = warranty.getAssignedTechnician();

            if (assignedTechnician != null
                    && assignedTechnician.getUser() != null) {

                socketService.send(
                        "/topic/employee-requests/"
                                + assignedTechnician.getUser().getId(),
                        requestQueryService.getMyRequests(
                                assignedTechnician,
                                null,
                                "ALL"
                        )
                );

                socketService.send(
                        "/topic/employee-request-details/" + request.getId(),
                        requestMapper.toEmployeeDetailsDto(request)
                );

                socketService.send(
                        "/topic/employee-warranty-details/" + warranty.getId(),
                        requestMapper.toEmployeeWarrantyDetailsDto(
                                warranty,
                                requestQueryService.getWarrantyTimeline(
                                        warranty.getId()
                                )
                        )
                );
            }

            sendDeliveryAppointmentNotification(request, customer, true);

            return;
        }

        // ==========================================
        // WARRANTY DELIVERY
        // ==========================================
        if (isWarrantyDelivery) {

            appointmentService.validateAppointment(
                    dto.getDeliveryDate(),
                    dto.getDeliveryTime()
            );

            if (warranty.getDeliveryLocation() != null) {
                throw new ApiException(
                        "تم اختيار موعد تسليم الضمان مسبقاً"
                );
            }

            Location location = locationRepository.findById(dto.getLocationId())
                    .orElseThrow(() -> new ApiException("الموقع غير موجود"));

            warranty.setDeliveryLocation(location);
            warranty.setDeliveryDate(dto.getDeliveryDate());
            warranty.setDeliveryTime(dto.getDeliveryTime());
            warranty.setUpdatedAt(LocalDateTime.now());

            warrantyRepo.save(warranty);

            socketService.send(
                    "/topic/warranty/" + customer.getUser().getId(),
                    warrantyService.toWarrantyResponseDto(warranty)
            );

            socketService.send(
                    "/topic/warranty-details/" + warranty.getId(),
                    warrantyService.toWarrantyDetailsDto(warranty)
            );

            socketService.send(
                    "/topic/availability",
                    appointmentService.getAllAvailability()
            );

            socketService.send(
                    "/topic/current-orders/" + customer.getUser().getId(),
                    carServiceRequestService.toCurrentDto(request)
            );

            // Employee notifications for warranty delivery
            Employee assignedTechnician = warranty.getAssignedTechnician();

            if (assignedTechnician != null
                    && assignedTechnician.getUser() != null) {

                socketService.send(
                        "/topic/employee-requests/"
                                + assignedTechnician.getUser().getId(),
                        requestQueryService.getMyRequests(
                                assignedTechnician,
                                null,
                                "ALL"
                        )
                );

                socketService.send(
                        "/topic/employee-request-details/" + request.getId(),
                        requestMapper.toEmployeeDetailsDto(request)
                );

                socketService.send(
                        "/topic/employee-warranty-details/" + warranty.getId(),
                        requestMapper.toEmployeeWarrantyDetailsDto(
                                warranty,
                                requestQueryService.getWarrantyTimeline(
                                        warranty.getId()
                                )
                        )
                );
            }

            sendDeliveryAppointmentNotification(request, customer, false);

            return;
        }

        // ==========================================
        // OTHER WARRANTY STATUSES
        // ==========================================
        if (warranty != null) {
            throw new ApiException(
                    "لا يمكن اختيار موعد حالياً لطلب الضمان"
            );
        }

        // ==========================================
        // NORMAL REQUEST DELIVERY
        // ==========================================
        if (request.getStaffStatus() != StaffRequestStatus.DELIVERY_IN_PROGRESS) {
            throw new ApiException(
                    "لا يمكن اختيار موعد التسليم حالياً"
            );
        }

        appointmentService.validateAppointment(
                dto.getDeliveryDate(),
                dto.getDeliveryTime()
        );

        if (Boolean.TRUE.equals(request.getCustomerSelectedDelivery())) {
            throw new ApiException(
                    "تم اختيار موعد التسليم مسبقاً"
            );
        }

        Location location = locationRepository.findById(dto.getLocationId())
                .orElseThrow(() -> new ApiException("الموقع غير موجود"));

        request.setDeliveryLocation(location);
        request.setDeliveryDate(dto.getDeliveryDate());
        request.setDeliveryTime(dto.getDeliveryTime());
        request.setCustomerSelectedDelivery(true);
        request.setLastUpdated(LocalDateTime.now());

        requestRepo.save(request);

        // Customer updates
        socketService.send(
                "/topic/current-orders/" + customer.getUser().getId(),
                carServiceRequestService.toCurrentDto(request)
        );

        socketService.send(
                "/topic/availability",
                appointmentService.getAllAvailability()
        );

        socketService.send(
                "/topic/request/" + request.getId(),
                carServiceRequestService.toDetailsDto(request)
        );

        // Employee updates for a normal request.
        // IMPORTANT: Do not access WarrantyRequest in this branch.
        Employee currentEmployee = request.getCurrentEmployee();

        if (currentEmployee != null && currentEmployee.getUser() != null) {

            socketService.send(
                    "/topic/employee-requests/" + currentEmployee.getUser().getId(),
                    requestQueryService.getMyRequests(
                            currentEmployee,
                            null,
                            "ALL"
                    )
            );

            socketService.send(
                    "/topic/employee-request-details/" + request.getId(),
                    requestMapper.toEmployeeDetailsDto(request)
            );
        }

        sendDeliveryAppointmentNotification(request, customer, false);
    }

    /**
     * Sends the appointment notification to the employee currently
     * responsible for the request, if one exists.
     */
    private void sendDeliveryAppointmentNotification(
            CarServiceRequest request,
            Customer customer,
            boolean warrantyReceiving
    ) {

        if (request.getCurrentEmployee() == null
                || request.getCurrentEmployee().getUser() == null) {
            return;
        }

        String body = warrantyReceiving
                ? "قام العميل بحجز موعد استلام سيارة الضمان للطلب #"
                + request.getOrderNumber()
                : "قام العميل بحجز موعد تسليم السيارة للطلب #"
                + request.getOrderNumber();
        String bodyEn = warrantyReceiving
                ? "The customer booked a warranty car pickup appointment for request #" + request.getOrderNumber()
                : "The customer booked a car delivery appointment for request #" + request.getOrderNumber();

        notificationService.sendForRequest(
                request.getCurrentEmployee().getUser(),
                NotificationType.APPOINTMENT_CONFIRMED,
                NotificationCategory.APPOINTMENT,
                request,
                "تم حجز موعد",
                body,
                "Appointment booked",
                bodyEn,
                (warrantyReceiving ? "WARRANTY_PICKUP_BOOKED:" : "DELIVERY_BOOKED:") + request.getId()
        );
    }

    @Transactional
    public void addCustomerNote(
            Integer requestId,
            String note,
            Customer customer
    ) {

        CarServiceRequest request =
                requestRepo.findById(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        if (!request.getCustomer().getId().equals(customer.getId())) {
            throw new ApiException("غير مصرح لك");
        }

        if (note == null || note.isBlank()) {
            throw new ApiException("الملاحظة مطلوبة");
        }

        RequestNote requestNote = new RequestNote();

        requestNote.setRequest(request);
        requestNote.setCustomer(customer);
        requestNote.setEmployee(null);
        requestNote.setNote(note.trim());
        requestNote.setRequestStatus(
                request.getStaffStatus()
        );
        requestNote.setType(RequestNoteType.CUSTOMER);
        requestNote.setCreatedAt(LocalDateTime.now());

        noteRepo.save(requestNote);
    }


}
