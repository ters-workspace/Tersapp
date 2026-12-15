package org.example.tears.Service;

import org.example.tears.Enums.*;
import org.example.tears.Mapper.PricingRequestMapper;
import org.example.tears.Mapper.RequestMapper;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;

import java.util.Base64;
import com.openhtmltopdf.bidi.support.ICUBidiReorderer;
import com.openhtmltopdf.bidi.support.ICUBidiSplitter;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RequestPricingService {

    private final CarServiceRequestRepository requestRepo;
    private final RequestPartRepository partRepo;
    private final RequestStatusHistoryRepository historyRepo;
    private final NotificationService notificationService;
    private final RequestReportRepository reportRepo;
    private final RequestNoteRepository noteRepo;
    private final RequestApprovalRepository approvalRepo;
    private final SocketService socketService;
    private final CarServiceRequestService carServiceRequestService;
    private final PricingRequestMapper pricingRequestMapper;
    private final RequestMapper requestMapper;
    private final RepairCycleService cycleService;
    private final PricingCycleRepository cycleRepo;
    // حقن بالحقل حتى لا يتغير المُنشئ المستخدم في الاختبارات
    @org.springframework.beans.factory.annotation.Autowired
    private org.example.tears.Repository.PurchaseTaskRepository purchaseTaskRepo;

    // =========================================================
    // موظف التسعير مسؤول عن تسعير القطع فقط:
    // بدء التسعير -> إدخال سعر الوحدة -> إنهاء التسعير وإعادة الطلب لموظف الصيانة.
    // لا ينشئ تقريرًا ولا يرسل شيئًا للعميل.
    // =========================================================

    @Transactional
    public void startPricing(Integer requestId, Employee employee){

        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        assertAssignedPricer(request, employee);

        if (request.getStaffStatus() != StaffRequestStatus.PRICING
                || (request.getPricingStatus() != PricingStatus.NEW
                    && request.getPricingStatus() != PricingStatus.PRICING)) {
            throw new ApiException("الطلب ليس بانتظار التسعير");
        }

        LocalDateTime now = LocalDateTime.now();
        request.setPricingStatus(PricingStatus.PRICING);
        request.setPricingAt(now);
        request.setLastUpdated(now);

        cycleService.currentCycle(requestId).ifPresent(cycle -> {
            if (cycle.getStatus() == PricingCycleStatus.SENT) {
                cycle.setStatus(PricingCycleStatus.IN_PROGRESS);
                cycle.setStartedAt(now);
                cycleRepo.save(cycle);
            }
        });

        requestRepo.save(request);

        socketService.send(
                "/topic/pricing-request-details/" +
                        request.getId(),

                pricingRequestMapper.toPricingDetailsDto(request)
        );
        socketService.send(
                "/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request)
        );
    }

    @Transactional
    public void pricingRequest(
            Integer requestId,
            PricingRequestDto dto,
            Employee pricingEmployee
    ) {

        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        assertAssignedPricer(request, pricingEmployee);

        if (request.getStaffStatus() != StaffRequestStatus.PRICING
                || request.getPricingStatus() != PricingStatus.PRICING) {
            throw new ApiException("يجب بدء التسعير أولاً");
        }

        if (dto == null || dto.getParts() == null || dto.getParts().isEmpty()) {
            throw new ApiException("يجب إرسال سعر قطعة واحدة على الأقل");
        }

        for (PricingPartDto item : dto.getParts()) {
            if (item.getPartId() == null) {
                throw new ApiException("رقم القطعة مطلوب");
            }
            if (item.getFinalPrice() == null || item.getFinalPrice() < 0) {
                throw new ApiException("سعر القطعة غير صحيح");
            }
        }

        for (PricingPartDto item : dto.getParts()) {

            RequestPart part = partRepo.findById(item.getPartId())
                    .orElseThrow(() -> new ApiException("القطعة غير موجودة"));

            if (part.getRequest() == null || !part.getRequest().getId().equals(requestId)) {
                throw new ApiException("القطعة لا تتبع هذا الطلب");
            }
            if (part.getReport() != null) {
                throw new ApiException("لا يمكن تسعير نسخة محفوظة في تقرير سابق");
            }
            if (cycleService.isPartPaid(part)) {
                // قطعة مدفوعة في دورة سابقة: سعرها ثابت، لا تُعاد تسعيرها
                if (item.getFinalPrice().equals(part.getFinalPrice())) {
                    continue;
                }
                throw new ApiException("القطعة \"" + part.getName() + "\" مدفوعة؛ لا يمكن تغيير سعرها");
            }

            String before = RepairCycleService.describe(part);

            // التسعير فقط: لا يغيّر الاسم أو الكمية أو الأجور
            part.setFinalPrice(item.getFinalPrice());
            part.setPriced(true);

            partRepo.save(part);
            cycleService.recordPartChange(request, part.getId(), PartChangeAction.PRICED,
                    pricingEmployee, before, RepairCycleService.describe(part));
        }

        request.setLastUpdated(LocalDateTime.now());

        requestRepo.save(request);
        socketService.send(
                "/topic/pricing-request-details/" +
                        request.getId(),

                pricingRequestMapper.toPricingDetailsDto(request)
        );
        socketService.send(
                "/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request)
        );
    }

    @Transactional
    public void finishPricing(
            Integer requestId,
            Employee pricingEmployee
    ) {

        CarServiceRequest request =
                requestRepo.findByIdForUpdate(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        assertAssignedPricer(request, pricingEmployee);

        if (request.getStaffStatus() != StaffRequestStatus.PRICING
                || request.getPricingStatus() != PricingStatus.PRICING) {
            throw new ApiException("الطلب ليس في مرحلة التسعير");
        }

        List<RequestPart> parts = cycleService.workingParts(requestId);

        if (parts.isEmpty()) {
            throw new ApiException("لا توجد قطع في الطلب");
        }

        boolean allPriced = parts.stream()
                .allMatch(part -> Boolean.TRUE.equals(part.getPriced())
                        && part.getFinalPrice() != null);

        if (!allPriced) {
            throw new ApiException("يجب تسعير جميع القطع أولاً");
        }

        // الحسابات الحالية للطلب (تُثبَّت في التقرير عند إنشائه من موظف الصيانة)
        RepairCycleService.Totals totals = cycleService.calculateTotals(request, parts);
        request.setOriginalPrice(totals.subtotal());
        request.setDiscount(totals.discount());
        request.setVatAmount(totals.vat());
        request.setFinalPrice((int) Math.round(totals.grandTotal()));
        request.setCouponValid(totals.couponApplied());

        LocalDateTime now = LocalDateTime.now();
        StaffRequestStatus previousStatus = request.getStaffStatus();

        request.setPricingStatus(PricingStatus.PRICED);
        request.setPricingCompletedAt(now);

        // يعود الطلب لموظف الصيانة بحالة إرفاق التقرير
        request.setCurrentEmployee(request.getAssignedTechnician());
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        request.setLastUpdated(now);

        cycleService.currentCycle(requestId).ifPresent(cycle -> {
            cycle.setStatus(PricingCycleStatus.PRICED);
            if (cycle.getStartedAt() == null) cycle.setStartedAt(now);
            cycle.setPricedAt(now);
            cycleRepo.save(cycle);
        });

        requestRepo.save(request);

        saveHistory(request, pricingEmployee.getId(), previousStatus);

        socketService.send(
                "/topic/pricing-request-details/" +
                        request.getId(),

                pricingRequestMapper.toPricingDetailsDto(request)
        );
        socketService.send(
                "/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request)
        );

        Employee technician = request.getAssignedTechnician();
        if (technician != null && technician.getUser() != null) {
            notificationService.sendForRequest(
                    technician.getUser(),
                    NotificationType.REQUEST_STATUS_CHANGED,
                    NotificationCategory.REQUEST,
                    request,
                    "اكتمل تسعير القطع",
                    "اكتمل تسعير قطع الطلب #" + request.getOrderNumber()
                            + "، يرجى مراجعة القطع والأسعار وإرفاق التقرير.",
                    "Parts pricing completed",
                    "Pricing of the parts of request #" + request.getOrderNumber()
                            + " is complete. Please review the parts and prices and attach the report.",
                    null
            );
        }
    }

    private void assertAssignedPricer(CarServiceRequest request, Employee employee) {
        if (employee == null
                || employee.getEmployeeRole() != EmployeeRole.PRICING
                || request.getAssignedPricingEmployee() == null
                || !request.getAssignedPricingEmployee().getId().equals(employee.getId())) {
            throw new ApiException("الطلب غير مسند لك");
        }
    }

    public ResponseEntity<byte[]> downloadPricingReport(
            Integer requestId,
            Employee employee
    ) throws Exception {

        RequestReport report =
                getAccessibleReport(requestId, employee);

        return generatePdf(report);
    }


    /** تقرير الموافقة: التقرير الذي اعتمده العميل وأُرسلت قطعه لموظف التسعير للشراء. */
    public ResponseEntity<byte[]> downloadApprovalReport(
            Integer requestId,
            Employee employee
    ) throws Exception {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        assertAssignedPricer(request, employee);
        RequestReport report = purchaseTaskRepo.findTopByRequest_IdOrderBySentAtDescIdDesc(requestId)
                .map(org.example.tears.Model.PurchaseTask::getReport)
                .orElseThrow(() -> new ApiException("لا يوجد تقرير موافقة لهذا الطلب بعد"));
        return generatePdf(report);
    }

    public ResponseEntity<byte[]> generatePdf(
            RequestReport report
    ) throws Exception {

        // =========================================
        // REQUEST
        // =========================================

        CarServiceRequest request =
                report.getRequest();


        // =========================================
        // PARTS
        // =========================================

        List<RequestPart> parts =
                partRepo.findByReport_Id(
                        report.getId()
                );


        // =========================================
        // TECHNICIAN NOTES
        // =========================================

        List<RequestNote> notes =
                noteRepo.findByRequestOrderByCreatedAtDesc(
                        request
                );


        // =========================================
        // BUILD PARTS ROWS
        // =========================================

        StringBuilder rows =
                new StringBuilder();


        double totalPartsPrice = 0;

        double totalLabor = 0;

        int index = 1;


        for (RequestPart part : parts) {

            // -------------------------
            // PART PRICE
            // -------------------------

            double partPrice =
                    part.getFinalPrice() == null
                            ? 0
                            : part.getFinalPrice();


            // -------------------------
            // QUANTITY
            // -------------------------

            int quantity =
                    part.getQuantity() == null
                            ? 0
                            : part.getQuantity();


            // -------------------------
            // LABOR
            // -------------------------

            double labor = LaborCostPolicy.laborTotal(part);


            // -------------------------
            // PARTS COST
            // -------------------------

            double partsCost =
                    partPrice * quantity;


            // -------------------------
            // ROW TOTAL
            // -------------------------

            double total =
                    partsCost + labor;


            // -------------------------
            // ACCUMULATE TOTALS
            // -------------------------

            totalPartsPrice += partsCost;

            totalLabor += labor;


            // -------------------------
            // ADD ROW
            // -------------------------

            rows.append("""
    <tr>

        <!-- LEFT : TOTAL -->
        <td class="money-value">
            <span dir="ltr">%s SAR</span>
        </td>

        <!-- LABOR -->
        <td class="money-value">
            <span dir="ltr">%s SAR</span>
        </td>

        <!-- PART PRICE -->
        <td class="money-value">
            <span dir="ltr">%s SAR</span>
        </td>

        <!-- QUANTITY -->
        <td class="part-number">
            <span dir="ltr">%d</span>
        </td>

        <!-- TYPE -->
        <td class="part-type">
            %s
        </td>

        <!-- PART NAME -->
        <td class="part-name">
            %s
        </td>

        <!-- RIGHT : INDEX -->
        <td class="part-number">
            <span dir="ltr">%d</span>
        </td>

    </tr>
    """.formatted(
                    formatMoney(total),
                    formatMoney(labor),
                    formatMoney(partPrice),
                    quantity,
                    escapeHtml(
                            part.getType() == null
                                    ? "-"
                                    : part.getType()
                    ),
                    escapeHtml(
                            part.getName() == null
                                    ? "-"
                                    : part.getName()
                    ),
                    index++
            ));
        }


        // =========================================
        // EMPTY PARTS
        // =========================================

        if (parts.isEmpty()) {

            rows.append("""
        <tr class="empty-row">

            <td colspan="7">
                لا توجد قطع مسجلة
            </td>

        </tr>
        """);
        }


        // =========================================
        // TOTALS
        // =========================================

        double subtotal =
                totalPartsPrice + totalLabor;


        // =========================================
        // DISCOUNT
        // =========================================

        double discount =
                request.getDiscount() == null
                        ? 0
                        : request.getDiscount();


        discount =
                Math.min(
                        discount,
                        subtotal
                );


        // =========================================
        // AFTER DISCOUNT
        // =========================================

        double afterDiscount =
                Math.max(
                        subtotal - discount,
                        0
                );


        // =========================================
        // VAT
        // =========================================

        double vat =
                request.getVatAmount() == null
                        ? afterDiscount * 0.15
                        : request.getVatAmount();


        // =========================================
        // GRAND TOTAL
        // =========================================

        double grandTotal =
                afterDiscount + vat;


        // =========================================
        // TECHNICIAN NOTES SECTION
        // =========================================

        String technicianNotesSection =
                "";


        if (!notes.isEmpty()
                && notes.get(0).getNote() != null
                && !notes.get(0)
                .getNote()
                .isBlank()) {

            technicianNotesSection =
                    """
                    <div class="section">
    
                        <table class="section-title-table">
    
                            <tr>
    
                                <td class="section-title-ar-cell">
                                    ملاحظات الفني
                                </td>
    
                                <td class="section-title-en-cell">
                                    Technician Notes
                                </td>
    
                            </tr>
    
                        </table>
    
    
                        <div class="notes-box">
                            %s
                        </div>
    
                    </div>
                    """.formatted(

                            escapeHtml(
                                    notes.get(0)
                                            .getNote()
                            )
                    );
        }


        // =========================================
        // LOAD LOGO
        // =========================================

        ClassPathResource logoResource =
                new ClassPathResource(
                        "reports/images/ters-logo.png"
                );


        String logoBase64 =
                Base64.getEncoder()
                        .encodeToString(

                                logoResource
                                        .getInputStream()
                                        .readAllBytes()
                        );


        // =========================================
        // LOAD HTML TEMPLATE
        // =========================================

        ClassPathResource resource =
                new ClassPathResource(
                        "templates/pricing-report.html"
                );


        String html =
                new String(

                        resource
                                .getInputStream()
                                .readAllBytes(),

                        StandardCharsets.UTF_8
                );


        // =========================================
        // REPLACE LOGO
        // =========================================

        html = html.replace(
                "${logo}",
                logoBase64
        );


        // =========================================
        // CUSTOMER
        // =========================================

        html = html.replace(
                "${customerName}",

                escapeHtml(
                        request.getCustomer()
                                .getUser()
                                .getFullName()
                )
        );


        // =========================================
        // ORDER NUMBER
        // =========================================

        html = html.replace(
                "${orderNumber}",

                escapeHtml(
                        request.getOrderNumber() == null
                                ? "-"
                                : request.getOrderNumber()
                )
        );


        // =========================================
        // REPORT NUMBER
        // =========================================

        html = html.replace(
                "${reportNumber}",

                escapeHtml(
                        report.getReportNumber() == null
                                ? "-"
                                : report.getReportNumber()
                )
        );


        // =========================================
        // CAR MODEL
        // =========================================

        html = html.replace(
                "${carModel}",

                escapeHtml(

                        request.getCar() == null
                                || request.getCar()
                                .getModel().getNameAr() == null

                                ? "-"

                                : request.getCar()
                                .getModel()
                                .getNameAr()
                )
        );


        // =========================================
        // SERVICE OPTION
        // =========================================

        html = html.replace(
                "${serviceOption}",

                escapeHtml(

                        request.getServiceOption() == null
                                ? "-"
                                : request.getServiceOption()
                                .getDisplayName()
                )
        );


        // =========================================
        // PHONE
        // =========================================

        html = html.replace(
                "${phone}",

                escapeHtml(

                        request.getCustomer() == null
                                || request.getCustomer()
                                .getUser() == null

                                ? "-"

                                : request
                                .getCustomer()
                                .getUser()
                                .getPhoneNumber()
                )
        );


        // =========================================
        // PROBLEM
        // =========================================

        html = html.replace(
                "${problem}",

                escapeHtml(

                        request.getProblemDescription() == null
                                || request
                                .getProblemDescription()
                                .isBlank()

                                ? "-"

                                : request
                                .getProblemDescription()
                )
        );


        // =========================================
        // PARTS ROWS
        // =========================================

        html = html.replace(
                "${rows}",
                rows.toString()
        );


        // =========================================
        // TOTALS
        // =========================================

        html = html.replace(
                "${partsTotal}",
                formatMoney(totalPartsPrice)
        );


        html = html.replace(
                "${laborTotal}",
                formatMoney(totalLabor)
        );


        html = html.replace(
                "${subtotal}",
                formatMoney(subtotal)
        );


        html = html.replace(
                "${discount}",
                formatMoney(discount)
        );


        html = html.replace(
                "${afterDiscount}",
                formatMoney(afterDiscount)
        );


        html = html.replace(
                "${vat}",
                formatMoney(vat)
        );


        html = html.replace(
                "${grandTotal}",
                formatMoney(grandTotal)
        );


        // =========================================
        // TECHNICIAN NOTES
        // =========================================

        html = html.replace(
                "${technicianNotesSection}",
                technicianNotesSection
        );


        // =========================================
        // PDF OUTPUT
        // =========================================

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();


        PdfRendererBuilder builder =
                new PdfRendererBuilder();


        // =========================================
        // RTL SUPPORT
        // =========================================

        builder.useUnicodeBidiSplitter(
                new ICUBidiSplitter
                        .ICUBidiSplitterFactory()
        );


        builder.useUnicodeBidiReorderer(
                new ICUBidiReorderer()
        );


        builder.defaultTextDirection(
                BaseRendererBuilder
                        .TextDirection
                        .RTL
        );


        // =========================================
        // CAIRO FONT
        // =========================================

        ClassPathResource cairoRegular =
                new ClassPathResource(
                        "fonts/Cairo-Regular.ttf"
                );

        ClassPathResource cairoBold =
                new ClassPathResource(
                        "fonts/Cairo-Bold.ttf"
                );

        builder.useFont(
                () -> {
                    try {
                        return cairoRegular.getInputStream();
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                },
                "Cairo",
                400,
                PdfRendererBuilder.FontStyle.NORMAL,
                true
        );

        builder.useFont(
                () -> {
                    try {
                        return cairoBold.getInputStream();
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                },
                "Cairo",
                700,
                PdfRendererBuilder.FontStyle.NORMAL,
                true
        );


        // =========================================
        // HTML
        // =========================================

        builder.withHtmlContent(

                html,

                new ClassPathResource("")
                        .getURL()
                        .toExternalForm()
        );


        // =========================================
        // OUTPUT
        // =========================================

        builder.toStream(
                output
        );


        builder.run();


        // =========================================
        // RESPONSE
        // =========================================

        return ResponseEntity
                .ok()

                .header(

                        HttpHeaders
                                .CONTENT_DISPOSITION,

                        "attachment;filename=pricing-report-"+report.getReportNumber()+".pdf"
                )

                .contentType(
                        MediaType.APPLICATION_PDF
                )

                .body(
                        output.toByteArray()
                );
    }



    private String formatMoney(double value) {
        return String.format(
                Locale.US,
                "%.2f",
                value
        );
    }
    private String escapeHtml(String value) {

        if (value == null) {
            return "-";
        }

        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }


    public ReportPreviewDto getEmpReport(
            Integer requestId,
            Employee employee
    ) {

        CarServiceRequest request =
                requestRepo.findById(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        // ==========================================
        // تحديد التقرير حسب الموظف
        // ==========================================

        RequestReport report =
                getAccessibleReport(
                        requestId,
                        employee
                );

        return buildEmployeeReportPreview(request, report);
    }

    public ReportPreviewDto getEmpReportByReportId(
            Integer reportId,
            Employee employee
    ) {
        RequestReport report = reportRepo.findById(reportId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        CarServiceRequest request = report.getRequest();
        if (request == null || !canEmployeeReadReport(employee, report, request)) {
            throw new ApiException("غير مصرح لك");
        }
        return buildEmployeeReportPreview(request, report);
    }

    public ResponseEntity<byte[]> downloadEmployeeReport(
            Integer reportId,
            Employee employee
    ) throws Exception {
        RequestReport report = reportRepo.findById(reportId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
        if (report.getRequest() == null
                || !canEmployeeReadReport(employee, report, report.getRequest())) {
            throw new ApiException("غير مصرح لك");
        }
        return generatePdf(report);
    }

    private boolean canEmployeeReadReport(
            Employee employee,
            RequestReport report,
            CarServiceRequest request
    ) {
        if (employee == null || employee.getId() == null) return false;
        if (employee.getEmployeeRole() == EmployeeRole.PRICING) {
            return request.getAssignedPricingEmployee() != null
                    && employee.getId().equals(request.getAssignedPricingEmployee().getId());
        }
        return (request.getAssignedTechnician() != null
                    && employee.getId().equals(request.getAssignedTechnician().getId()))
                || (report.getCreatedBy() != null
                    && employee.getId().equals(report.getCreatedBy().getId()));
    }

    private ReportPreviewDto buildEmployeeReportPreview(
            CarServiceRequest request,
            RequestReport report
    ) {
        List<RequestPart> parts = partRepo.findByReport_Id(report.getId());
        ReportPreviewDto dto =
                new ReportPreviewDto();

        dto.setRequestId(
                request.getId()
        );
        dto.setReportId(report.getId());
        dto.setReportNumber(report.getReportNumber());
        dto.setVersion(report.getVersion());
        dto.setVersionType(report.getVersionType());
        dto.setReportDate(report.getCreatedAt());
        String reportName = report.getVersionType() == ReportVersionType.PRICING
                ? "تقرير التسعير"
                : report.getVersionType() == ReportVersionType.CUSTOMER_MODIFICATION
                ? "التقرير المعدل" : "تقرير الصيانة";
        dto.setReportName(report.getVersion() == null ? reportName
                : reportName + " - الإصدار " + report.getVersion());
        dto.setFileUrl("/api/v1/tears/employee/requests/reports/"
                + report.getId() + "/download");

        dto.setOrderNumber(
                request.getOrderNumber()
        );

        dto.setCustomerName(
                request.getCustomer()
                        .getUser()
                        .getFullName()
        );

        dto.setCarModel(
                request.getCar()
                        .getModel()
                        .getName()
        );

        dto.setProblemDescription(
                request.getProblemDescription()
        );

        dto.setServiceType(
                request.getServiceOption()
                        .name()
        );

        approvalRepo.findByReport_Id(report.getId())
                .ifPresentOrElse(a -> {
                    dto.setCustomerApproved(a.getApproved());
                    dto.setReportStatus(a.getApproved() == null
                            ? CustomerReportStatus.PENDING
                            : a.getApproved()
                                    ? CustomerReportStatus.APPROVED
                                    : CustomerReportStatus.REJECTED);
                }, () -> dto.setReportStatus(CustomerReportStatus.PENDING));

        List<CustomerReportPartDto> list =
                new ArrayList<>();

        int totalPartsPrice = 0;
        int totalLabor = 0;

        for (RequestPart part : parts) {

            CustomerReportPartDto p =
                    new CustomerReportPartDto();

            p.setPartId(
                    part.getId()
            );

            p.setName(
                    part.getName()
            );

            p.setQuantity(
                    part.getQuantity()
            );

            p.setFinalPrice(
                    part.getFinalPrice()
            );

            p.setLaborCost(
                    part.getLaborCost()
            );

            p.setType(
                    part.getType()
            );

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

            int total =
                    partsCost + labor;

            p.setTotal(
                    (double) total
            );

            totalPartsPrice +=
                    partsCost;

            totalLabor +=
                    labor;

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

    public void clonePartsToReport(
            CarServiceRequest request,
            RequestReport report
    ) {
        cycleService.snapshotParts(request, report);
    }


    RequestReport getAccessibleReport(
            Integer requestId,
            Employee employee
    ) {

        if (employee == null || employee.getId() == null) {
            throw new ApiException("غير مصرح لك");
        }

        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        if (employee.getEmployeeRole() == EmployeeRole.PRICING) {

            if (request.getAssignedPricingEmployee() == null
                    || !employee.getId().equals(request.getAssignedPricingEmployee().getId())) {
                throw new ApiException("الطلب غير مسند لك");
            }

            // التقارير الجديدة ينشئها موظف الصيانة وترتبط بدورة التسعير؛
            // التقارير القديمة أنشأها موظف التسعير نفسه.
            RequestReport report = reportRepo
                    .findTopByRequest_IdAndPricingCycle_PricingEmployee_IdOrderByVersionDesc(
                            requestId,
                            employee.getId()
                    )
                    .or(() -> reportRepo
                            .findTopByRequest_IdAndCreatedBy_IdAndVersionTypeOrderByVersionDesc(
                                    requestId,
                                    employee.getId(),
                                    ReportVersionType.PRICING
                            ))
                    .orElseThrow(() ->
                            new ApiException(
                                    "لا يوجد تقرير لدورة تسعير هذا الموظف"
                            )
                    );
            if (report.getRequest() == null || !requestId.equals(report.getRequest().getId())) {
                throw new ApiException("غير مصرح لك");
            }
            return report;
        }

        RequestReport report = reportRepo
                .findByRequest_IdAndLatestTrue(requestId)
                .orElseThrow(() ->
                        new ApiException(
                                "لا يوجد تقرير"
                        )
                );

        boolean assignedTechnician = request.getAssignedTechnician() != null
                && employee.getId().equals(request.getAssignedTechnician().getId());
        boolean reportAuthor = report.getCreatedBy() != null
                && employee.getId().equals(report.getCreatedBy().getId());
        if (!assignedTechnician && !reportAuthor) {
            throw new ApiException("غير مصرح لك");
        }
        return report;
    }


    private void saveHistory(
            CarServiceRequest req,
            Integer empId,
            StaffRequestStatus previousStatus
    ) {

        RequestStatusHistory h = new RequestStatusHistory();

        h.setRequest(req);
        h.setPreviousStaffStatus(previousStatus);
        h.setStaffStatus(req.getStaffStatus());
        h.setCustomerStatus(req.getCustomerStatus());
        h.setPricingStatus(req.getPricingStatus());

        h.setChangedBy(empId);
        h.setChangedAt(LocalDateTime.now());

        historyRepo.save(h);
    }

}
