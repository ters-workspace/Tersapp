package org.example.tears;

import org.example.tears.Config.ConfigurationSecurity;
import org.example.tears.Controller.EmployeeRequestController;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Repository.UserRepository;
import org.example.tears.Service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** اختبار 10: لا يستطيع غير موظف الصيانة الوصول لمسارات الاستلام أو تغيير الحالة. */
@WebMvcTest(controllers = EmployeeRequestController.class)
@Import(ConfigurationSecurity.class)
class ReceivingEndpointsRoleSecurityTest {

    private static final String BASE = "/api/v1/tears/employee/requests/5";

    @Autowired MockMvc mvc;

    @MockBean AuthService authService;
    @MockBean RequestWorkflowService requestWorkflowService;
    @MockBean PartsService partsService;
    @MockBean RequestQueryService requestQueryService;
    @MockBean RequestPricingService requestPricingService;
    @MockBean PricingAssignmentService pricingAssignmentService;
    @MockBean RepairReportService repairReportService;
    @MockBean PartApprovalService partApprovalService;
    @MockBean RepairFlowService repairFlowService;
    @MockBean JwtUtil jwtUtil;
    @MockBean UserRepository userRepository;

    private final MockMultipartFile image =
            new MockMultipartFile("images", "a.jpg", "image/jpeg", new byte[]{1});

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotUseReceivingEndpoints() throws Exception {
        allReceivingCalls().forEach(this::expectForbidden);
        verifyNoInteractions(requestWorkflowService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCannotUseTechnicianReceivingEndpoints() throws Exception {
        allReceivingCalls().forEach(this::expectForbidden);
        verifyNoInteractions(requestWorkflowService);
    }

    @Test
    void anonymousCannotUseReceivingEndpoints() throws Exception {
        for (ThrowingCall call : allReceivingCalls()) {
            int code = call.run().andReturn().getResponse().getStatus();
            assertNotEquals(200, code);
        }
        verifyNoInteractions(requestWorkflowService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeRoleWithoutEmployeeProfileIsRejectedBeforeAnyUpload() throws Exception {
        // المستخدم هنا ليس كيان User للنظام، فلا يوجد ملف موظف مرتبط => يُرفض قبل استدعاء الخدمة
        int code = mvc.perform(multipart(BASE + "/receive/images").file(image).with(csrf()))
                .andReturn().getResponse().getStatus();
        assertNotEquals(200, code);
        verifyNoInteractions(requestWorkflowService);
    }

    private java.util.List<ThrowingCall> allReceivingCalls() {
        return java.util.List.of(
                () -> mvc.perform(multipart(BASE + "/receive/images").file(image).with(csrf())),
                () -> mvc.perform(multipart(BASE + "/receive").file(image).with(csrf())),
                () -> mvc.perform(post(BASE + "/receive/complete").with(csrf())),
                () -> mvc.perform(put(BASE + "/status").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RECEIVED\"}"))
        );
    }

    private void expectForbidden(ThrowingCall call) {
        try {
            call.run().andExpect(status().isForbidden());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @FunctionalInterface
    interface ThrowingCall {
        ResultActions run() throws Exception;
    }
}
