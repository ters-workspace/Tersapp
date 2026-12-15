package org.example.tears.Controller;

import lombok.RequiredArgsConstructor;
import org.example.tears.DTO.EmployeeReportCardDto;
import org.example.tears.DTO.AdminRequestStatusOverrideDto;
import org.example.tears.DTO.ReportPreviewDto;
import org.example.tears.Api.ApiResponse;
import org.example.tears.Model.User;
import org.example.tears.Service.AuthService;
import org.example.tears.Service.AdminRequestManagementService;
import org.example.tears.Service.PartsService;
import org.example.tears.DTO.AddPartsDto;
import org.example.tears.DTO.AdminPartDto;
import org.example.tears.DTO.PartsDetailsDto;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.example.tears.Api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.tears.OutDTO.EmployeeRequestDetailsDto;
import org.example.tears.Service.AdminRequestReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tears/admin/requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminRequestReportController {

    private final AdminRequestReportService adminRequestReportService;
    private final AdminRequestManagementService adminRequestManagementService;
    private final AuthService authService;
    private final PartsService partsService;
    private final org.example.tears.Service.RepairReportService repairReportService;
    private final org.example.tears.Service.RepairFlowService repairFlowService;

    // الإدارة ترسل تقرير التسعير (آخر إصدار) للعميل، ومنها إعادة الإرسال بعد معالجة تذكرة
    @PostMapping("/{requestId}/reports/send")
    public ApiResponse sendPricingReport(@PathVariable Integer requestId, HttpServletRequest request) {
        User admin = authService.getAuthenticatedUser(request);
        repairReportService.adminSendLatestReport(requestId, admin);
        return new ApiResponse(true, "تم إرسال تقرير التسعير للعميل");
    }

    @GetMapping("/{requestId}/cycles")
    public ApiResponse getCycles(@PathVariable Integer requestId, HttpServletRequest request) {
        User admin = authService.getAuthenticatedUser(request);
        return new ApiResponse(true, "تم جلب دورات الطلب", repairFlowService.getCycles(requestId, admin));
    }

    @GetMapping("/{requestId}/purchase")
    public ApiResponse getPurchase(@PathVariable Integer requestId, HttpServletRequest request) {
        User admin = authService.getAuthenticatedUser(request);
        return new ApiResponse(true, "تم جلب مهمة الشراء", repairFlowService.getCurrentPurchase(requestId, admin));
    }

    @PutMapping("/{requestId}/status-override")
    public ApiResponse overrideStatus(
            @PathVariable Integer requestId,
            @Valid @RequestBody AdminRequestStatusOverrideDto dto,
            HttpServletRequest request
    ) {
        User admin = authService.getAuthenticatedUser(request);
        adminRequestManagementService.overrideStatus(requestId, dto, admin);
        return new ApiResponse(true, "تم تحديث حالة الطلب إدارياً");
    }

    @GetMapping("/{requestId}/parts")
    public PartsDetailsDto getParts(@PathVariable Integer requestId) {
        return partsService.getParts(requestId, null);
    }

    @PostMapping("/{requestId}/parts")
    public ApiResponse addParts(@PathVariable Integer requestId,
                                @Valid @RequestBody AddPartsDto dto,
                                HttpServletRequest request) {
        User admin = authService.getAuthenticatedUser(request);
        partsService.adminAddParts(requestId, dto, admin.getId());
        return new ApiResponse(true, "تمت إضافة القطع");
    }

    @PutMapping("/{requestId}/parts/{partId}")
    public ApiResponse updatePart(@PathVariable Integer requestId,
                                  @PathVariable Integer partId,
                                  @Valid @RequestBody AdminPartDto dto,
                                  HttpServletRequest request) {
        User admin = authService.getAuthenticatedUser(request);
        partsService.adminUpdatePart(requestId, partId, dto, admin.getId());
        return new ApiResponse(true, "تم تحديث القطعة");
    }

    @DeleteMapping("/{requestId}/parts/{partId}")
    public ApiResponse deletePart(@PathVariable Integer requestId,
                                  @PathVariable Integer partId,
                                  HttpServletRequest request) {
        User admin = authService.getAuthenticatedUser(request);
        partsService.adminDeletePart(requestId, partId, admin.getId());
        return new ApiResponse(true, "تم حذف القطعة");
    }

    @GetMapping("/{requestId}/details")
    public EmployeeRequestDetailsDto getRequestDetails(@PathVariable Integer requestId) {
        return adminRequestReportService.getRequestDetails(requestId);
    }

    @GetMapping("/{requestId}/reports")
    public List<EmployeeReportCardDto> getRequestReports(@PathVariable Integer requestId) {
        return adminRequestReportService.getReports(requestId);
    }

    @GetMapping("/{requestId}/reports/{reportId}/preview")
    public ApiResponse previewReport(
            @PathVariable Integer requestId,
            @PathVariable Integer reportId
    ) {
        ReportPreviewDto preview = adminRequestReportService.previewReport(requestId, reportId);
        return new ApiResponse(true, "تم جلب التقرير", preview);
    }

    @GetMapping("/{requestId}/reports/{reportId}/download")
    public ResponseEntity<byte[]> downloadReport(
            @PathVariable Integer requestId,
            @PathVariable Integer reportId
    ) throws Exception {
        return adminRequestReportService.downloadReport(requestId, reportId);
    }
}
