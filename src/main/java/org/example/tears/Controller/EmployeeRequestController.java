package org.example.tears.Controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.*;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Enums.WarrantyStatus;
import org.example.tears.Model.Employee;
import org.example.tears.Model.User;
import org.example.tears.OutDTO.EmployeeRequestDetailsDto;
import org.example.tears.Service.*;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tears/employee/requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('EMPLOYEE')")
public class EmployeeRequestController {

    private final RequestWorkflowService workflowService;
    private final PartsService partsService;
    private final RequestQueryService requestQueryService;
    private final AuthService authService;
    private final RequestPricingService requestPricingService;
    private final PricingAssignmentService pricingAssignmentService;
    private final RepairReportService repairReportService;
    private final PartApprovalService partApprovalService;
    private final RepairFlowService repairFlowService;


    @GetMapping("/my/requests")
    public List<EmployeeRequestResponseDto> myRequests(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) StaffRequestStatus status,
            @RequestParam(required = false, defaultValue = "ALL") String type
    ) {
        return requestQueryService.getMyRequests(
                user.getEmployee(),
                status,
                type
        );
    }

    @GetMapping("/details/{id}")
    public EmployeeRequestDetailsDto getRequestDetails(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ){

        return requestQueryService.getRequestDetails(
                id,
                user.getEmployee()
        );

    }

    @GetMapping("/requests/count/all")
    public ResponseEntity<Long> getAllCount() {
        return ResponseEntity.ok(requestQueryService.getAllRequestsCount());
    }

    @GetMapping("/my/requests/count")
    public long myRequestsCount(@AuthenticationPrincipal User user) {
        return requestQueryService.getMyNewRequestsCount(user.getEmployee());
    }


    @GetMapping("/requests/search")
    public List<RequestSummaryDto> search(

            @RequestParam(required = false)
            String orderNumber,

            @RequestParam(required = false)
            String plateArabic,

            @RequestParam(required = false)
            String plateEnglish
    ) {

        return requestQueryService.search(
                orderNumber,
                plateArabic,
                plateEnglish
        );
    }

    @GetMapping("/my/search")
    public List<EmployeeRequestResponseDto> searchMyRequests(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) String orderNumber,
            @RequestParam(required = false) String plateArabic,
            @RequestParam(required = false) String plateEnglish
    ) {

        return requestQueryService.searchMyRequests(
                user.getEmployee(),
                orderNumber,
                plateArabic,
                plateEnglish
        );
    }



    @PutMapping("/{id}/status")
    public ApiResponse updateStatus(
            @PathVariable Integer id,
            @RequestBody UpdateStatusDTO dto,
            @AuthenticationPrincipal User user
    ) {
        workflowService.updateStatus(
                id,
                dto.getStatus(),
                user.getEmployee().getId(),
                dto.getNote());

        return new ApiResponse(true, "تم تحديث الحالة بنجاح");
    }


    @PostMapping(value = "/{id}/receive", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse receiveCar(
            @PathVariable Integer id,
            @RequestParam(required = false) String note,
            @RequestPart(value = "images", required = false) List<MultipartFile> images,
            @AuthenticationPrincipal User user
    ) {

        VehicleReceivingUploadResultDto result = workflowService.receiveCar(
                id,
                requireEmployee(user).getId(),
                note,
                images
        );

        return new ApiResponse(result.getFailedCount() == 0,
                receivingMessage(result), result);
    }

    private String receivingMessage(VehicleReceivingUploadResultDto result) {
        String base = result.isReadyToComplete()
                ? "اكتملت صور الاستلام وتم استلام السيارة"
                : "تم حفظ " + result.getSessionImageCount() + " من "
                        + result.getMinimumRequired() + " صور استلام";
        return result.getFailedCount() == 0
                ? base
                : base + "، وفشل حفظ " + result.getFailedCount() + " صورة ولم تُحتسب";
    }

    @PostMapping(value = "/{id}/receive/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse uploadReceivingImages(
            @PathVariable Integer id,
            @RequestPart(value = "images", required = false) List<MultipartFile> images,
            @AuthenticationPrincipal User user
    ) {
        Employee employee = requireEmployee(user);
        if (images == null || images.isEmpty()) {
            throw new ApiException("لم يتم إرسال أي صورة");
        }
        VehicleReceivingUploadResultDto result = workflowService.uploadReceivingImages(
                id, employee.getId(), images);
        return new ApiResponse(result.getFailedCount() == 0,
                receivingMessage(result), result);
    }

    @DeleteMapping("/{id}/receive/images/{imageId}")
    public ApiResponse deleteReceivingImage(
            @PathVariable Integer id,
            @PathVariable Integer imageId,
            @AuthenticationPrincipal User user
    ) {
        long remaining = workflowService.deleteReceivingImage(id, imageId, requireEmployee(user).getId());
        return new ApiResponse(true, "تم حذف الصورة",
                java.util.Map.of("savedCount", remaining,
                        "requiredCount", VehicleReceivingImageService.MIN_RECEIVING_IMAGES,
                        "maxCount", VehicleReceivingImageService.MAX_RECEIVING_IMAGES));
    }

    @PostMapping("/{id}/receive/complete")
    public ApiResponse completeCarReceiving(
            @PathVariable Integer id,
            @RequestParam(required = false) String note,
            @AuthenticationPrincipal User user
    ) {
        workflowService.completeVehicleReceiving(id, requireEmployee(user).getId(), note);
        return new ApiResponse(true, "تم تأكيد استلام السيارة");
    }

    @GetMapping("/{id}/timeline")
    public ApiResponse getTimeline(@PathVariable Integer id){

        return new ApiResponse(
                true,
                "تم جلب التسلسل الزمني",
                workflowService.getTimeline(id)
        );
    }



    // إضافة قطعة
    @PostMapping("/{id}/add-parts")
    public ApiResponse addParts(
            @PathVariable Integer id,
            @Valid @RequestBody AddPartsDto dto,
            @AuthenticationPrincipal User user
    ) {

        partsService.addParts(id, dto, requireEmployee(user));

        return new ApiResponse(true, "تم تسجيل القطع بنجاح");
    }

    // عرض موظفي التسعير المتاحين للطلب
    @GetMapping("/{id}/pricing-employees")
    public ApiResponse getPricingEmployees(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {

        if (user.getEmployee() == null) {
            throw new ApiException("غير مصرح");
        }

        return new ApiResponse(
                true,
                "تم جلب موظفي التسعير",
                pricingAssignmentService.getAvailablePricingEmployees(
                        id,
                        user.getEmployee()
                )
        );
    }


    // إسناد الطلب لموظف التسعير المختار
    @PostMapping("/{id}/assign-pricing-employee")
    public ApiResponse assignPricingEmployee(
            @PathVariable Integer id,
            @RequestBody AssignPricingEmployeeDto dto,
            @AuthenticationPrincipal User user
    ) {

        if (user.getEmployee() == null) {
            throw new ApiException("غير مصرح");
        }

        pricingAssignmentService.assignPricingEmployee(
                id,
                dto.getPricingEmployeeId(),
                user.getEmployee()
        );

        return new ApiResponse(
                true,
                "تم إسناد الطلب لموظف التسعير بنجاح"
        );
    }


    // تعديل قطعة مسجلة
    @PutMapping("/{id}/parts/{partId}")
    public ApiResponse updatePart(
            @PathVariable Integer id,
            @PathVariable Integer partId,
            @Valid @RequestBody PartDto dto,
            @AuthenticationPrincipal User user
    ) {

        partsService.updatePart(id, partId, dto, requireEmployee(user));

        return new ApiResponse(true, "تم تعديل القطعة بنجاح");
    }

    // حذف قطعة مسجلة
    @DeleteMapping("/{id}/parts/{partId}")
    public ApiResponse deletePart(
            @PathVariable Integer id,
            @PathVariable Integer partId,
            @AuthenticationPrincipal User user
    ) {

        partsService.deletePart(id, partId, requireEmployee(user));

        return new ApiResponse(true, "تم حذف القطعة بنجاح");
    }

    // اختيار موظف التسعير (يحفظ الاختيار فقط، بدون إرسال ولا إشعار)
    @PutMapping("/{id}/pricing-employee")
    public ApiResponse selectPricingEmployee(
            @PathVariable Integer id,
            @RequestBody AssignPricingEmployeeDto dto,
            @AuthenticationPrincipal User user
    ) {

        pricingAssignmentService.selectPricingEmployee(
                id,
                dto.getPricingEmployeeId(),
                requireEmployee(user)
        );

        return new ApiResponse(true, "تم اختيار موظف التسعير");
    }

    // ملخص ما قبل الإرسال: وصف المشكلة + المسعّر المختار + القطع والأجور
    @GetMapping("/{id}/pricing-summary")
    public ApiResponse getPricingSummary(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {

        return new ApiResponse(
                true,
                "تم جلب الملخص",
                pricingAssignmentService.getSummary(id, requireEmployee(user))
        );
    }

    // إرسال القطع للمسعّر (بعد نافذة التأكيد)
    @PostMapping("/{id}/send-to-pricing")
    public ApiResponse sendToPricing(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {

        pricingAssignmentService.sendToPricing(id, requireEmployee(user));

        return new ApiResponse(true, "تم إرسال القطع للمسعّر");
    }

    private Employee requireEmployee(User user) {

        if (user == null || user.getEmployee() == null) {
            throw new ApiException("غير مصرح");
        }

        return user.getEmployee();
    }


    @GetMapping("/{id}/get-parts")
    public ApiResponse getParts(
            @PathVariable Integer id,
            HttpServletRequest request
    ){

        User user = authService.getAuthenticatedUser(request);

        return new ApiResponse(
                true,
                "تم جلب القطع",
                partsService.getParts(
                        id,
                        user.getEmployee()
                )
        );
    }

    // معاينة التقرير
    @GetMapping("/{requestId}/report")
    public ApiResponse previewReport(
            @PathVariable Integer requestId,
            HttpServletRequest request
    ) {

        User user = authService.getAuthenticatedUser(request);

        return new ApiResponse(
                true,
                "تم جلب التقرير",
                requestPricingService.getEmpReport(
                        requestId,
                        user.getEmployee()
                )
        );
    }

    @GetMapping("/reports/{reportId}/preview")
    public ApiResponse previewReportVersion(
            @PathVariable Integer reportId,
            HttpServletRequest request
    ) {
        User user = authService.getAuthenticatedUser(request);
        return new ApiResponse(true, "تم جلب التقرير", requestPricingService
                .getEmpReportByReportId(reportId, requireEmployee(user)));
    }

    @GetMapping("/reports/{reportId}/download")
    public ResponseEntity<byte[]> downloadReportVersion(
            @PathVariable Integer reportId,
            HttpServletRequest request
    ) throws Exception {
        User user = authService.getAuthenticatedUser(request);
        return requestPricingService.downloadEmployeeReport(
                reportId, requireEmployee(user));
    }


    // ==========================================
    // تقارير الإصلاح (موظف الصيانة)
    // ==========================================

    // إنشاء إصدار تقرير جديد بعد مراجعة القطع والأسعار
    @PostMapping("/{id}/reports")
    public ApiResponse createRepairReport(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم إنشاء التقرير",
                repairReportService.createReport(id, requireEmployee(user)));
    }

    // إرسال آخر إصدار للعميل (نفس send-to-customer)
    @PostMapping("/{id}/reports/send")
    public ApiResponse sendRepairReport(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        repairReportService.sendLatestReport(id, requireEmployee(user));
        return new ApiResponse(true, "تم إرسال التقرير للعميل");
    }

    // ==========================================
    // الشراء وفاتورة الإصلاح ودورات الطلب (موظف الصيانة)
    // ==========================================

    // إرسال القطع المعتمدة والمدفوعة لموظف التسعير للشراء → «جاري شراء القطع»
    @PostMapping("/{id}/purchase/send")
    public ApiResponse sendToPurchasing(
            @PathVariable Integer id,
            @Valid @RequestBody(required = false) PurchaseSendDto dto,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم إرسال القطع لموظف التسعير للشراء",
                repairFlowService.sendToPurchasing(id, requireEmployee(user), dto == null ? null : dto.getNote()));
    }

    // مهمة الشراء الحالية (حالتها والقطع؛ تفاصيل الفواتير لمن يحق له فقط)
    @GetMapping("/{id}/purchase")
    public ApiResponse getPurchase(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم جلب مهمة الشراء",
                repairFlowService.getCurrentPurchase(id, user));
    }

    // إرفاق فاتورة الإصلاح (شرط الانتقال إلى «قيد الاختبار»)
    @PostMapping(value = "/{id}/repair-invoices", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse uploadRepairInvoice(
            @PathVariable Integer id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "note", required = false) String note,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم إرفاق فاتورة الإصلاح",
                repairFlowService.uploadRepairInvoice(id, file, note, requireEmployee(user)));
    }

    // تاريخ دورات الطلب: الفحص، التسعير، الشراء، الإصلاح
    @GetMapping("/{id}/cycles")
    public ApiResponse getCycles(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم جلب دورات الطلب",
                repairFlowService.getCycles(id, user));
    }

    // كل إصدارات التقارير مع نسخة القطع والمبالغ ودورة التسعير
    @GetMapping("/{id}/reports/history")
    public ApiResponse getRepairReportHistory(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم جلب سجل التقارير",
                repairReportService.getReportHistory(id, requireEmployee(user)));
    }

    // قطع العمل مع قرار العميل وحالة السداد والجاهزية للإصلاح (المدفوعة مقفلة)
    @GetMapping("/{id}/parts/payment-status")
    public ApiResponse getPartsPaymentStatus(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم جلب حالة القطع",
                partApprovalService.getTechnicianPartStatuses(id, requireEmployee(user)));
    }

    // دورات التسعير
    @GetMapping("/{id}/pricing-cycles")
    public ApiResponse getPricingCycles(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم جلب دورات التسعير",
                repairReportService.getPricingCycles(id, requireEmployee(user)));
    }

    // سجل تعديلات القطع
    @GetMapping("/{id}/parts/history")
    public ApiResponse getPartsHistory(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم جلب سجل تعديلات القطع",
                repairReportService.getPartHistory(id, requireEmployee(user)));
    }

    // إرسال التقرير للعميل
    @PutMapping("/{requestId}/send-to-customer")
    public ApiResponse sendToCustomer(
            @PathVariable Integer requestId,
            @AuthenticationPrincipal User user
    ){

        workflowService.sendToCustomer(
                requestId,
                user.getEmployee()
        );

        return new ApiResponse(true,"تم إرسال التقرير للعميل");
    }

    @PatchMapping("/warranty/{warrantyId}/status")
    public ApiResponse updateWarrantyStatus(
            @PathVariable Integer warrantyId,
            @RequestParam WarrantyStatus status,
            @AuthenticationPrincipal User user
    ) {

        if (user.getEmployee() == null) {
            throw new ApiException("غير مصرح");
        }

        workflowService.updateWarrantyStatus(
                warrantyId,
                status,
                user.getEmployee().getId()
        );

        return new ApiResponse(
                true,
                "تم تحديث حالة طلب الضمان"
        );
    }

    @PostMapping(
            value = "/warranty/{warrantyId}/receive",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ApiResponse receiveWarrantyCar(
            @PathVariable Integer warrantyId,
            @RequestPart("images") List<MultipartFile> images,
            @AuthenticationPrincipal User user
    ) {

        if (user.getEmployee() == null) {
            throw new ApiException("غير مصرح");
        }

        workflowService.receiveWarrantyCar(
                warrantyId,
                user.getEmployee().getId(),
                images
        );

        return new ApiResponse(
                true,
                "تم استلام السيارة لطلب الضمان"
        );
    }
    @GetMapping("/warranty/{warrantyId}/timeline")
    public ApiResponse getWarrantyTimeline(
            @PathVariable Integer warrantyId
    ) {

        return new ApiResponse(
                true,
                "تم جلب سجل حالات الضمان",
                workflowService.getEmployeeWarrantyTimeline(warrantyId)
        );
    }

    @GetMapping("/warranty/{warrantyId}/details")
    public ApiResponse getEmployeeWarrantyDetails(
            @PathVariable Integer warrantyId,
            @AuthenticationPrincipal User user
    ) {

        if (user.getEmployee() == null) {
            throw new ApiException("غير مصرح");
        }

        EmployeeWarrantyDetailsDto data =
                workflowService.getEmployeeWarrantyDetails(
                        warrantyId,
                        user.getEmployee()
                );

        return new ApiResponse(
                true,
                "تم جلب تفاصيل طلب الضمان",
                data
        );
    }

}
