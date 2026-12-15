package org.example.tears;

import org.example.tears.Config.ConfigurationSecurity;
import org.example.tears.Controller.AdminRequestReportController;
import org.example.tears.Controller.CustomerRequestController;
import org.example.tears.Controller.EmployeeRequestController;
import org.example.tears.Controller.PricingController;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Repository.UserRepository;
import org.example.tears.DTO.ReportPreviewDto;
import org.example.tears.Service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.ResponseEntity;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AdminRequestReportController.class,
        CustomerRequestController.class,
        EmployeeRequestController.class,
        PricingController.class
})
@Import(ConfigurationSecurity.class)
class ReportControllerRoleSecurityTest {

    @Autowired MockMvc mvc;

    @MockBean AdminRequestReportService adminRequestReportService;
    @MockBean AdminRequestManagementService adminRequestManagementService;
    @MockBean AuthService authService;
    @MockBean CarServiceRequestService carServiceRequestService;
    @MockBean RequestApprovalService requestApprovalService;
    @MockBean PaymentIntentService paymentIntentService;
    @MockBean WarrantyService warrantyService;
    @MockBean RequestWorkflowService requestWorkflowService;
    @MockBean PartsService partsService;
    @MockBean RequestQueryService requestQueryService;
    @MockBean RequestPricingService requestPricingService;
    @MockBean PricingAssignmentService pricingAssignmentService;
    @MockBean RepairReportService repairReportService;
    @MockBean PartApprovalService partApprovalService;
    @MockBean RepairFlowService repairFlowService;
    @MockBean PricingQueryService pricingQueryService;
    @MockBean JwtUtil jwtUtil;
    @MockBean UserRepository userRepository;

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminRoleCanReachDedicatedReportRoute() throws Exception {
        mvc.perform(get("/api/v1/tears/admin/requests/3/reports"))
                .andExpect(status().isOk());
        verify(adminRequestReportService).getReports(3);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachReportIdPreviewAndDownloadRoutes() throws Exception {
        when(adminRequestReportService.previewReport(3, 31)).thenReturn(new ReportPreviewDto());
        when(adminRequestReportService.downloadReport(3, 31))
                .thenReturn(ResponseEntity.ok(new byte[]{1}));

        mvc.perform(get("/api/v1/tears/admin/requests/3/reports/31/preview"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/tears/admin/requests/3/reports/31/download"))
                .andExpect(status().isOk());
        verify(adminRequestReportService).previewReport(3, 31);
        verify(adminRequestReportService).downloadReport(3, 31);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReachAdminReports() throws Exception {
        mvc.perform(get("/api/v1/tears/admin/requests/3/reports"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminRequestReportService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotReachAdminReports() throws Exception {
        mvc.perform(get("/api/v1/tears/admin/requests/3/reports"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminRequestReportService);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerRoleIsDeniedFromLegacyAndReportIdEmployeeRoutes() throws Exception {
        mvc.perform(get("/api/v1/tears/employee/requests/3/report"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tears/employee/requests/reports/31/preview"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeRoleIsDeniedFromCustomerReportRoutes() throws Exception {
        mvc.perform(get("/api/v1/tears/customer/requests/reports/31/preview"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tears/customer/requests/reports/31/download"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerRoleIsDeniedFromLegacyPricingDownloadRoute() throws Exception {
        mvc.perform(get("/api/v1/tears/pricing/requests/3/download_report"))
                .andExpect(status().isForbidden());
    }
}
