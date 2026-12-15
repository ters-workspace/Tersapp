package org.example.tears;

import org.example.tears.Config.ConfigurationSecurity;
import org.example.tears.Controller.AuthController;
import org.example.tears.Controller.UserController;
import org.example.tears.DTO.TokenResponseDto;
import org.example.tears.Enums.UserRole;
import org.example.tears.Enums.UserStatus;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Model.User;
import org.example.tears.Repository.UserRepository;
import org.example.tears.Service.AuthService;
import org.example.tears.Service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression (طبقة الأمان الفعلية: ConfigurationSecurity + JwtAuthenticationFilter + @PreAuthorize):
 * dev/delete، make-admin، users/delete، change-password، الحساب المعطّل، والدور من قاعدة البيانات.
 * ويتحقق أن dev/admin-token بقي عامًا كما هو.
 */
@WebMvcTest(controllers = {AuthController.class, UserController.class})
@Import(ConfigurationSecurity.class)
class SecurityHardeningEndpointsTest {

    private static final String AUTH = "/api/v1/tears/auth";
    private static final String USERS = "/api/v1/tears/users";

    @Autowired MockMvc mvc;

    @MockBean AuthService authService;
    @MockBean UserService userService;
    @MockBean JwtUtil jwtUtil;
    @MockBean UserRepository userRepository;

    // ================= auth/dev/delete/{phone} =================

    @Test
    void anonymousCannotDeleteUsersByPhone() throws Exception {
        mvc.perform(delete(AUTH + "/dev/delete/0500000000").with(csrf()))
                .andExpect(status().isUnauthorized());
        verify(authService, never()).deleteByPhone(anyString(), any());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotDeleteUsersByPhone() throws Exception {
        mvc.perform(delete(AUTH + "/dev/delete/0500000000").with(csrf()))
                .andExpect(status().isForbidden());
        verify(authService, never()).deleteByPhone(anyString(), any());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotDeleteUsersByPhone() throws Exception {
        mvc.perform(delete(AUTH + "/dev/delete/0500000000").with(csrf()))
                .andExpect(status().isForbidden());
        verify(authService, never()).deleteByPhone(anyString(), any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminReachesDeleteByPhone() throws Exception {
        mvc.perform(delete(AUTH + "/dev/delete/0500000000").with(csrf()))
                .andExpect(status().isOk());
        verify(authService).deleteByPhone(eq("0500000000"), any());
    }

    // ================= users/dev/make-admin/{userId} =================

    @Test
    void anonymousCannotPromote() throws Exception {
        mvc.perform(put(USERS + "/dev/make-admin/5").with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotPromote() throws Exception {
        mvc.perform(put(USERS + "/dev/make-admin/5").with(csrf()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotPromote() throws Exception {
        mvc.perform(put(USERS + "/dev/make-admin/5").with(csrf()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminReachesPromotion() throws Exception {
        int code = mvc.perform(put(USERS + "/dev/make-admin/5").with(csrf()))
                .andReturn().getResponse().getStatus();
        assertNotEquals(403, code);
        verify(userService).makeOneAdmin(eq(5), any());
    }

    // ================= users/delete/{userId} =================

    @Test
    void anonymousCannotDeleteUsers() throws Exception {
        mvc.perform(delete(USERS + "/delete/5").with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void authenticatedDeleteGoesThroughOwnershipCheck() throws Exception {
        mvc.perform(delete(USERS + "/delete/5").with(csrf()));
        verify(userService).deleteUser(eq(5), any());
    }

    // ================= change-password =================

    @Test
    void anonymousCannotChangePassword() throws Exception {
        mvc.perform(put(AUTH + "/change-password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"x\",\"confirmPassword\":\"x\"}"))
                .andExpect(status().isUnauthorized());
        verify(authService, never()).changePassword(any(), any());
    }

    // ================= الحساب المعطّل والدور الفعلي =================

    private void bearer(String token, String tokenRole, User dbUser) {
        when(jwtUtil.getTokenType(token)).thenReturn("ACCESS");
        when(jwtUtil.getPhoneFromToken(token)).thenReturn(dbUser.getPhoneNumber());
        when(jwtUtil.getRoleFromToken(token)).thenReturn(tokenRole);
        when(userRepository.findByPhoneNumber(dbUser.getPhoneNumber())).thenReturn(Optional.of(dbUser));
    }

    private static User dbUser(UserRole role, UserStatus status) {
        User u = new User();
        u.setId(77);
        u.setPhoneNumber("+966544444444");
        u.setRole(role);
        u.setStatus(status);
        return u;
    }

    @Test
    void disabledEmployeeWithStillValidTokenIsRejected() throws Exception {
        bearer("old-token", "EMPLOYEE", dbUser(UserRole.EMPLOYEE, UserStatus.INACTIVE));

        mvc.perform(get(USERS + "/employee/profile").header("Authorization", "Bearer old-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("ACCOUNT_DISABLED"));
        verifyNoInteractions(userService);
    }

    @Test
    void activeUserWithValidTokenStillWorks() throws Exception {
        bearer("good-token", "EMPLOYEE", dbUser(UserRole.EMPLOYEE, UserStatus.ACTIVE));

        mvc.perform(get(USERS + "/employee/profile").header("Authorization", "Bearer good-token"));
        verify(userService).getEmProfile(any());
    }

    @Test
    void roleComesFromTheDatabaseNotFromTheToken() throws Exception {
        // توكن قديم يحمل ADMIN لمستخدم صار عميلًا: لا يصل لمسار الأدمن
        bearer("stale-admin", "ADMIN", dbUser(UserRole.CUSTOMER, UserStatus.ACTIVE));

        mvc.perform(put(USERS + "/dev/make-admin/5").header("Authorization", "Bearer stale-admin").with(csrf()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    void disabledUserCannotDeleteByPhoneEvenWithAdminToken() throws Exception {
        bearer("disabled-admin", "ADMIN", dbUser(UserRole.ADMIN, UserStatus.INACTIVE));

        mvc.perform(delete(AUTH + "/dev/delete/0500000000").header("Authorization", "Bearer disabled-admin").with(csrf()))
                .andExpect(status().isUnauthorized());
        verify(authService, never()).deleteByPhone(anyString(), any());
    }

    // ================= الاستثناء: dev/admin-token بلا تغيير =================

    @Test
    void devAdminTokenStaysPublic() throws Exception {
        when(authService.generateDevAdminTokens())
                .thenReturn(new TokenResponseDto("a", "r", 1, 2, "Bearer"));

        mvc.perform(post(AUTH + "/dev/admin-token").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("a"));
    }

    @Test
    void publicAuthEndpointsStayPublic() throws Exception {
        mvc.perform(post(AUTH + "/employee/verify").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"e@example.test\",\"otp\":\"123456\"}"))
                .andExpect(status().isOk());
        verify(authService).verifyEmployeeOtp("e@example.test", "123456");
    }
}
