package org.example.tears.Controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.*;
import org.example.tears.Enums.ReportApprovalFilter;
import org.example.tears.Model.User;
import org.example.tears.OutDTO.RequestResponseDto;
import org.example.tears.Service.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import java.util.List;

@RestController
    @RequestMapping("/api/v1/tears/customer/requests")
    @RequiredArgsConstructor
    @PreAuthorize("hasRole(\"CUSTOMER\")")
    public class CustomerRequestController {

        private final AuthService authService;
        private final CarServiceRequestService requestService;
        private final RequestApprovalService requestApprovalService;
        private final PaymentIntentService paymentIntentService;
    private final WarrantyService warrantyService;
    private final PartApprovalService partApprovalService;



    // طلباتي
        @GetMapping("/my")
        public List<RequestResponseDto> myRequests(
                @AuthenticationPrincipal User user
        ) {
            return requestService
                    .getMyRequests(user.getCustomer().getId());
        }



    @GetMapping("/requests/{reportId}/report/download")
    public ResponseEntity<byte[]> downloadCustomerReport(
            @PathVariable Integer reportId,
            HttpServletRequest request
    ) throws Exception {

        User user = authService.getAuthenticatedUser(request);

        return requestApprovalService.downloadCustomerReportByReportId(
                reportId,
                user.getCustomer()
        );
    }

    @GetMapping("/reports/{reportId}/download")
    public ResponseEntity<byte[]> downloadCustomerReportVersion(
            @PathVariable Integer reportId,
            HttpServletRequest request
    ) throws Exception {
        User user = authService.getAuthenticatedUser(request);
        return requestApprovalService.downloadCustomerReportByReportId(
                reportId,
                user.getCustomer()
        );
    }

    @GetMapping("/reports/{reportId}/preview")
    public ApiResponse previewCustomerReportVersion(
            @PathVariable Integer reportId,
            HttpServletRequest request
    ) {
        User user = authService.getAuthenticatedUser(request);
        return new ApiResponse(
                true,
                "تم جلب التقرير",
                requestApprovalService.getReportByReportId(
                        reportId,
                        user.getCustomer()
                )
        );
    }

    @GetMapping("/{requestId}/timeline")
    public List<CustomerRequestTimelineItemDto> customerRequestTimeline(
            @PathVariable Integer requestId,
            HttpServletRequest request
    ) {
        User user = authService.getAuthenticatedUser(request);
        return requestApprovalService.getCustomerRequestTimeline(
                requestId,
                user.getCustomer()
        );
    }

    @GetMapping("/requests/{reportId}/report")
    public ApiResponse previewCustomerReport(
            @PathVariable Integer reportId,
            HttpServletRequest request
    ){

        User user = authService.getAuthenticatedUser(request);

        return new ApiResponse(
                true,
                "تم جلب التقرير",
                requestApprovalService.getReportByReportId(
                        reportId,
                        user.getCustomer()
                )
        );
    }

    @GetMapping("/reports")
    public List<CustomerReportCardDto> myReports(
            @RequestParam(required = false,
                    defaultValue = "ALL")
            ReportApprovalFilter status,
            HttpServletRequest request
    ) {

        User user = authService.getAuthenticatedUser(request);

        return requestApprovalService.getCustomerReports(
                user.getCustomer(),
                status
        );
    }


        @PostMapping("/{requestId}/final-payment")
        public CheckoutResponse createFinalPayment(
                @PathVariable Integer requestId,
                @RequestBody(required = false) FinalPaymentCouponDto dto,
                HttpServletRequest request
        ){

            return paymentIntentService.createFinalCheckout(
                    requestId,
                    dto == null ? null : dto.getCouponCode(),
                    request
            );
        }

        // معاينة مبلغ الدفع للقطع المعتمدة غير المدفوعة (كوبون الدفع اختياري)
        @GetMapping("/{requestId}/final-payment/preview")
        public PartPaymentPreviewDto previewPartPayment(
                @PathVariable Integer requestId,
                @RequestParam(required = false) String couponCode,
                HttpServletRequest request
        ) {
            return paymentIntentService.previewPartPayment(requestId, couponCode, request);
        }

        // إلغاء محاولة دفع قائمة (القطع تبقى غير مدفوعة)
        @PostMapping("/{requestId}/final-payment/{paymentIntentId}/cancel")
        public ApiResponse cancelPartPayment(
                @PathVariable Integer requestId,
                @PathVariable Integer paymentIntentId,
                HttpServletRequest request
        ) {
            paymentIntentService.cancelFinalPayment(paymentIntentId, request);
            return new ApiResponse(true, "تم إلغاء محاولة الدفع");
        }

        // ========== موافقة العميل لكل قطعة ==========

        // آخر تقرير مرسل بقطعه: قرار كل قطعة وحالة سدادها + الملخص
        @GetMapping("/{requestId}/approval")
        public PartApprovalReportDto currentApprovalReport(
                @PathVariable Integer requestId,
                HttpServletRequest request
        ) {
            User user = authService.getAuthenticatedUser(request);
            return partApprovalService.getCurrentReport(requestId, user.getCustomer());
        }

        // إصدار محدد (للسجل)
        @GetMapping("/reports/{reportId}/approval")
        public PartApprovalReportDto approvalReportVersion(
                @PathVariable Integer reportId,
                HttpServletRequest request
        ) {
            User user = authService.getAuthenticatedUser(request);
            return partApprovalService.getReport(reportId, user.getCustomer());
        }

        @GetMapping("/{requestId}/approval/summary")
        public PartApprovalSummaryDto approvalSummary(
                @PathVariable Integer requestId,
                HttpServletRequest request
        ) {
            User user = authService.getAuthenticatedUser(request);
            return partApprovalService.getSummary(requestId, user.getCustomer());
        }

        // قرار قطعة واحدة
        @PutMapping("/{requestId}/reports/{reportId}/parts/{partId}/decision")
        public PartApprovalReportDto decidePart(
                @PathVariable Integer requestId,
                @PathVariable Integer reportId,
                @PathVariable Integer partId,
                @Valid @RequestBody PartDecisionInputDto dto,
                HttpServletRequest request
        ) {
            User user = authService.getAuthenticatedUser(request);
            return partApprovalService.decide(requestId, reportId, partId, dto, user.getCustomer());
        }

        // قرارات عدة قطع دفعة واحدة (كلها أو لا شيء)
        @PutMapping("/{requestId}/reports/{reportId}/parts/decisions")
        public PartApprovalReportDto decideParts(
                @PathVariable Integer requestId,
                @PathVariable Integer reportId,
                @Valid @RequestBody PartDecisionsInputDto dto,
                HttpServletRequest request
        ) {
            User user = authService.getAuthenticatedUser(request);
            return partApprovalService.decideAll(requestId, reportId, dto.getDecisions(), user.getCustomer());
        }

        // سجل القرارات والمدفوعات لكل الإصدارات
        @GetMapping("/{requestId}/approval/history")
        public CustomerApprovalHistoryDto approvalHistory(
                @PathVariable Integer requestId,
                HttpServletRequest request
        ) {
            User user = authService.getAuthenticatedUser(request);
            return partApprovalService.getHistory(requestId, user.getCustomer());
        }

        @PostMapping("/{requestId}/final-payment/discount-preview")
        public CouponCalculationResponse previewFinalPaymentDiscount(
                @PathVariable Integer requestId,
                @Valid @RequestBody FinalPaymentCouponDto dto,
                HttpServletRequest request
        ) {
            return paymentIntentService.previewFinalPaymentCoupon(
                    requestId, dto.getCouponCode(), request);
        }

//    @PutMapping("/{requestId}/reject")
//    public ApiResponse oldrejectReport(
//            @PathVariable Integer requestId) {
//
//        requestApprovalService.reject(requestId);
//
//        return new ApiResponse(
//                true,
//                "تم رفض التقرير"
//        );
//    }

    @PutMapping("/{requestId}/reject")
    public ApiResponse reject(
            @PathVariable Integer requestId,
            @RequestBody @Valid RejectReportDto dto,
            HttpServletRequest request
    ) {

        User user = authService.getAuthenticatedUser(request);

        requestApprovalService.reject(
                requestId,
                dto,
                user.getCustomer()
        );

        return new ApiResponse(
                true,
                "تم رفض التقرير"
        );
    }

    @PutMapping("/{requestId}/modify")
    public ApiResponse modifyReport(
            @PathVariable Integer requestId,
            @RequestBody CustomerModifyReportDto dto,
            HttpServletRequest request) {

        User user = authService.getAuthenticatedUser(request);

        requestApprovalService.requestModification(
                requestId,
                dto,
                user.getCustomer());

        return new ApiResponse(
                true,
                "تم إرسال طلب التعديل"
        );
    }

    @PutMapping("/{requestId}/delivery")
    public ApiResponse scheduleDelivery(
            @PathVariable Integer requestId,
            @RequestBody DeliveryRequestDto dto,
            HttpServletRequest request
    ){

        User user = authService.getAuthenticatedUser(request);

        requestApprovalService.chooseDelivery(
                requestId,
                dto,
                user.getCustomer()
        );

        return new ApiResponse(
                true,
                "تم تحديد موعد التسليم"
        );
    }

    @PostMapping(
            value = "/{requestId}/warranty",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ApiResponse createWarranty(
            @PathVariable Integer requestId,
            @RequestPart("dto") String dtoJson,
            @RequestPart(required = false) List<MultipartFile> images,
            HttpServletRequest request
    ) throws Exception {

        WarrantyRequestDto dto =
                new ObjectMapper().readValue(dtoJson, WarrantyRequestDto.class);

        User user = authService.getAuthenticatedUser(request);


        WarrantyRequestSummaryDto response =
                warrantyService.createWarrantyRequest(
                        requestId,
                        dto,
                        images,
                        user.getCustomer()
                );

        return new ApiResponse(
                true,
                "تم إرسال طلب الضمان",
                response
        );
    }


    @GetMapping("/warranty")
    public List<WarrantyResponseDto> myWarrantyRequests(
            HttpServletRequest request
    ){

        User user = authService.getAuthenticatedUser(request);

        return warrantyService.getCustomerWarrantyRequests(
                user.getCustomer()
        );
    }

    @GetMapping("/warranty/{id}/details")
    public WarrantyDetailsDto details(
            @PathVariable Integer id,
            HttpServletRequest request
    ){

        User user = authService.getAuthenticatedUser(request);

        return warrantyService.details(
                id,
                user.getCustomer()
        );
    }


}

