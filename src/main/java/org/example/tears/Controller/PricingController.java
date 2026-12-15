package org.example.tears.Controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.example.tears.Service.AuthService;
import org.springframework.security.core.Authentication;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.PricingRequestCardDto;
import org.example.tears.DTO.PricingRequestDetailsDto;
import org.example.tears.DTO.PricingRequestDto;
import org.example.tears.Model.User;
import org.example.tears.Service.PricingQueryService;
import org.example.tears.Service.RequestPricingService;
import org.example.tears.Service.RepairFlowService;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tears/pricing")
@RequiredArgsConstructor
public class PricingController {

        private final RequestPricingService requestPricingService;
        private final PricingQueryService pricingQueryService;
    private final AuthService authService;
    private final RepairFlowService repairFlowService;

    // ================= الشراء (موظف التسعير) =================

    // مهمة الشراء الحالية: القطع المعتمدة والمدفوعة + فواتير الشراء التي رفعها
    @GetMapping("/requests/{requestId}/purchase")
    public ApiResponse getPurchase(
            @PathVariable Integer requestId,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم جلب مهمة الشراء",
                repairFlowService.getCurrentPurchase(requestId, user));
    }

    // إرفاق فاتورة شراء (للتقرير المعتمد كاملًا؛ يمكن أكثر من فاتورة، ويُمنع تكرار نفس الملف)
    @PostMapping(value = "/requests/{requestId}/purchase/invoices", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse uploadPurchaseInvoice(
            @PathVariable Integer requestId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "note", required = false) String note,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم إرفاق فاتورة الشراء",
                repairFlowService.uploadPurchaseInvoice(requestId, file, note, user.getEmployee()));
    }

    // إنهاء الشراء وإعادة الطلب لموظف الصيانة (يتطلب فاتورة شراء واحدة على الأقل)
    @PutMapping("/requests/{requestId}/purchase/complete")
    public ApiResponse completePurchase(
            @PathVariable Integer requestId,
            @AuthenticationPrincipal User user
    ) {
        return new ApiResponse(true, "تم إنهاء الشراء وإعادة الطلب لموظف الصيانة",
                repairFlowService.completePurchase(requestId, user.getEmployee()));
    }


    @PutMapping("/requests/{requestId}/start")
    public ApiResponse startPricing(
            @PathVariable Integer requestId,
            @AuthenticationPrincipal User user
    ){

        requestPricingService.startPricing(
                requestId,
                user.getEmployee()
        );

        return new ApiResponse(true, "تم بدء التسعير");
    }


    @GetMapping("/my/requests")
    public List<PricingRequestCardDto> myRequests(
            @AuthenticationPrincipal User user
    ) {
        return pricingQueryService.getMyRequests(
                user.getEmployee()
        );
    }


    @GetMapping("/requests/{id}/details")
    public PricingRequestDetailsDto getDetails(
            @PathVariable Integer id,
            @AuthenticationPrincipal User user
    ) {

        return pricingQueryService.getRequestDetails(
                id,
                user.getEmployee()
        );
    }


    @PutMapping("/requests/{requestId}/prising")
    public ApiResponse pricingRequest(
            @PathVariable Integer requestId,
            @RequestBody PricingRequestDto dto,
            @AuthenticationPrincipal User user
    ){
        requestPricingService.pricingRequest(
                requestId,
                dto,
                user.getEmployee()
        );
        return new ApiResponse(true,"تم حفظ التسعير");
    }


    @PutMapping("/requests/{requestId}/finish-pricing")
    public ApiResponse finishPricing(
            @PathVariable Integer requestId,
            @AuthenticationPrincipal User user
    ) {

        requestPricingService.finishPricing(
                requestId,
                user.getEmployee()
        );

        return new ApiResponse(
                true,
                "تم إنهاء التسعير وإنشاء التقرير"
        );
    }




    @GetMapping("/requests/{requestId}/approval-report/download")
    public ResponseEntity<byte[]> downloadApprovalReport(
            @PathVariable Integer requestId,
            HttpServletRequest request
    ) throws Exception {
        User user = authService.getAuthenticatedUser(request);
        return requestPricingService.downloadApprovalReport(requestId, user.getEmployee());
    }

    @GetMapping("/requests/{requestId}/download_report")
    public ResponseEntity<byte[]> downloadReport(
            @PathVariable Integer requestId,
            HttpServletRequest request
    ) throws Exception {

        User user = authService.getAuthenticatedUser(request);

        return requestPricingService.downloadPricingReport(
                requestId,
                user.getEmployee()
        );
    }


}