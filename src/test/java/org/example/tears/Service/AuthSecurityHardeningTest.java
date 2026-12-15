package org.example.tears.Service;

import org.example.tears.Api.ApiException;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.TokenResponseDto;
import org.example.tears.Enums.UserRole;
import org.example.tears.Enums.UserStatus;
import org.example.tears.InpDTO.LoginDTO;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Model.RefreshToken;
import org.example.tears.Model.User;
import org.example.tears.Repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Regression: تقوية المصادقة (employee/verify، الحساب المعطّل، توكن Refresh مكان Access، dev/delete)،
 * مع التأكد أن الاستثناءين (dev/admin-token و OTP الثابت) لم يتغيرا.
 */
class AuthSecurityHardeningTest {

    private static final String EMAIL = "employee@example.test";
    private static final String PHONE = "+966511111111";

    private UserRepository userRepo;
    private PasswordEncoder encoder;
    private JwtUtil jwtUtil;
    private RefreshTokenRepository refreshTokenRepository;
    private MutableClock clock;
    private EmployeeLoginChallengeService challenges;
    private AuthService auth;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        jwtUtil = mock(JwtUtil.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        clock = new MutableClock(Instant.parse("2026-12-13T10:00:00Z"));
        challenges = new EmployeeLoginChallengeService(clock);
        auth = new AuthService(
                userRepo,
                encoder,
                mock(PasswordResetTokenRepository.class),
                jwtUtil,
                refreshTokenRepository,
                mock(EmployeeRepository.class),
                mock(WalletRepository.class),
                challenges
        );
        when(jwtUtil.generateAccessToken(anyString(), anyString())).thenReturn("access");
        when(jwtUtil.generateRefreshToken(anyString())).thenReturn("refresh");
    }

    private User user(int id, UserRole role, UserStatus status) {
        User u = new User();
        u.setId(id);
        u.setEmail(EMAIL);
        u.setPhoneNumber(PHONE);
        u.setRole(role);
        u.setStatus(status);
        u.setPassword("hash");
        return u;
    }

    private void passwordStep(User u) {
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(u));
        when(encoder.matches("secret", "hash")).thenReturn(true);
        LoginDTO dto = new LoginDTO();
        dto.setEmail(EMAIL);
        dto.setPassword("secret");
        auth.loginEmployee(dto);
    }

    // ================= employee/verify =================

    @Test
    void employeeVerifyWithoutPasswordStepIssuesNoToken() {
        User u = user(7, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(u));

        ApiException e = assertThrows(ApiException.class, () -> auth.verifyEmployeeOtp(EMAIL, "123456"));
        assertEquals(AuthService.EMPLOYEE_LOGIN_REQUIRED, e.getMessage());
        verify(jwtUtil, never()).generateAccessToken(anyString(), anyString());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void employeeVerifyAfterPasswordStepIssuesTokensOnceOnly() {
        User u = user(7, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        passwordStep(u);

        TokenResponseDto tokens = auth.verifyEmployeeOtp(EMAIL, "123456");
        assertEquals("access", tokens.getAccessToken());

        // التحدي يُستهلك: لا يمكن إعادة استخدامه للحصول على توكن ثانٍ
        assertThrows(ApiException.class, () -> auth.verifyEmployeeOtp(EMAIL, "123456"));
    }

    @Test
    void wrongPasswordDoesNotOpenTheOtpStep() {
        User u = user(7, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(u));
        when(encoder.matches(anyString(), anyString())).thenReturn(false);
        LoginDTO dto = new LoginDTO();
        dto.setEmail(EMAIL);
        dto.setPassword("wrong");
        assertThrows(ApiException.class, () -> auth.loginEmployee(dto));

        assertThrows(ApiException.class, () -> auth.verifyEmployeeOtp(EMAIL, "123456"));
        verify(jwtUtil, never()).generateAccessToken(anyString(), anyString());
    }

    @Test
    void passwordStepExpiresAfterValidity() {
        User u = user(7, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        passwordStep(u);
        clock.advance(EmployeeLoginChallengeService.VALIDITY.plusSeconds(1));

        ApiException e = assertThrows(ApiException.class, () -> auth.verifyEmployeeOtp(EMAIL, "123456"));
        assertEquals(AuthService.EMPLOYEE_LOGIN_REQUIRED, e.getMessage());
    }

    @Test
    void employeeVerifyNeverReactivatesADisabledAccount() {
        User u = user(7, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        passwordStep(u);
        u.setStatus(UserStatus.INACTIVE); // عُطّل بين الخطوتين

        ApiException e = assertThrows(ApiException.class, () -> auth.verifyEmployeeOtp(EMAIL, "123456"));
        assertEquals(AuthService.ACCOUNT_DISABLED_TEXT, e.getMessage());
        assertEquals(UserStatus.INACTIVE, u.getStatus());
        verify(userRepo, never()).save(u);
        verify(jwtUtil, never()).generateAccessToken(anyString(), anyString());
    }

    @Test
    void employeeVerifyRejectsCustomers() {
        User u = user(7, UserRole.CUSTOMER, UserStatus.ACTIVE);
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(u));
        challenges.issue(7);

        assertThrows(ApiException.class, () -> auth.verifyEmployeeOtp(EMAIL, "123456"));
        verify(jwtUtil, never()).generateAccessToken(anyString(), anyString());
    }

    // ================= customer/verify (ثغرة مشابهة) =================

    @Test
    void customerVerifyDoesNotIssueTokensToEmployeesOrAdmins() {
        for (UserRole role : new UserRole[]{UserRole.EMPLOYEE, UserRole.ADMIN}) {
            User u = user(9, role, UserStatus.ACTIVE);
            when(userRepo.findByPhoneNumber(PHONE)).thenReturn(Optional.of(u));
            assertThrows(ApiException.class, () -> auth.verifyCustomerOtp(PHONE, "123456"));
        }
        verify(jwtUtil, never()).generateAccessToken(anyString(), anyString());
    }

    @Test
    void customerVerifyDoesNotReactivateADisabledCustomer() {
        User u = user(9, UserRole.CUSTOMER, UserStatus.INACTIVE);
        when(userRepo.findByPhoneNumber(PHONE)).thenReturn(Optional.of(u));

        assertThrows(ApiException.class, () -> auth.verifyCustomerOtp(PHONE, "123456"));
        assertEquals(UserStatus.INACTIVE, u.getStatus());
        verify(jwtUtil, never()).generateAccessToken(anyString(), anyString());
    }

    // ================= Refresh / Access =================

    @Test
    void disabledAccountCannotRefreshItsToken() {
        User u = user(7, UserRole.EMPLOYEE, UserStatus.INACTIVE);
        RefreshToken stored = new RefreshToken();
        stored.setToken("old-refresh");
        stored.setUser(u);
        stored.setRevoked(false);
        stored.setExpiresAt(LocalDateTime.now().plusDays(1));
        when(refreshTokenRepository.findByToken("old-refresh")).thenReturn(Optional.of(stored));
        when(jwtUtil.getTokenType("old-refresh")).thenReturn("REFRESH");

        ApiException e = assertThrows(ApiException.class, () -> auth.refreshToken("old-refresh"));
        assertEquals(401, e.getStatus());
        assertEquals("REFRESH_TOKEN_INVALID", e.getMessage());
        assertTrue(stored.getRevoked());
        verify(jwtUtil, never()).generateAccessToken(anyString(), anyString());
    }

    @Test
    void authenticatedUserRequiresAnAccessTokenOfAnActiveAccount() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer t");
        User u = user(7, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        when(jwtUtil.getPhoneFromToken("t")).thenReturn(PHONE);
        when(userRepo.findByPhoneNumber(PHONE)).thenReturn(Optional.of(u));

        when(jwtUtil.getTokenType("t")).thenReturn("REFRESH");
        ApiException refresh = assertThrows(ApiException.class, () -> auth.getAuthenticatedUser(request));
        assertEquals(401, refresh.getStatus());

        when(jwtUtil.getTokenType("t")).thenReturn("ACCESS");
        assertSame(u, auth.getAuthenticatedUser(request));

        u.setStatus(UserStatus.INACTIVE);
        ApiException disabled = assertThrows(ApiException.class, () -> auth.getAuthenticatedUser(request));
        assertEquals(401, disabled.getStatus());
    }

    // ================= dev/delete =================

    @Test
    void deleteByPhoneIsForAdminsOnlyAndNotForTheirOwnAccount() {
        User customer = user(1, UserRole.CUSTOMER, UserStatus.ACTIVE);
        User employee = user(2, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        User admin = user(3, UserRole.ADMIN, UserStatus.ACTIVE);
        admin.setPhoneNumber("+966522222222");

        for (User actor : new User[]{null, customer, employee}) {
            ApiException e = assertThrows(ApiException.class, () -> auth.deleteByPhone("+966533333333", actor));
            assertEquals(403, e.getStatus());
        }
        assertThrows(ApiException.class, () -> auth.deleteByPhone(admin.getPhoneNumber(), admin));
        verify(userRepo, never()).deleteByPhoneNumber(anyString());

        ApiResponse ok = auth.deleteByPhone("+966533333333", admin);
        assertTrue(ok.isSuccess());
        verify(userRepo).deleteByPhoneNumber("+966533333333");
    }

    // ================= الاستثناءان: بلا تغيير =================

    @Test
    void devAdminTokenStillIssuesAdminTokensWithoutLogin() {
        User admin = user(3, UserRole.ADMIN, UserStatus.ACTIVE);
        when(userRepo.findByPhoneNumber(anyString())).thenReturn(Optional.of(admin));

        TokenResponseDto tokens = auth.generateDevAdminTokens();
        assertEquals("access", tokens.getAccessToken());
        verify(jwtUtil).generateAccessToken(PHONE, "ADMIN");
    }

    @Test
    void fixedOtpStillWorksForCustomers() {
        User u = user(9, UserRole.CUSTOMER, UserStatus.ACTIVE);
        when(userRepo.findByPhoneNumber(PHONE)).thenReturn(Optional.of(u));

        assertThrows(ApiException.class, () -> auth.verifyCustomerOtp(PHONE, "000000"));
        ApiResponse ok = auth.verifyCustomerOtp(PHONE, "123456");
        assertTrue(ok.isSuccess());
    }

    @Test
    void fixedOtpStillWorksForEmployees() {
        User u = user(7, UserRole.EMPLOYEE, UserStatus.ACTIVE);
        passwordStep(u);
        assertThrows(ApiException.class, () -> auth.verifyEmployeeOtp(EMAIL, "000000"));
        assertNotNull(auth.verifyEmployeeOtp(EMAIL, "123456"));
    }

    /** ساعة قابلة للتقديم لاختبار انتهاء مهلة خطوة كلمة المرور. */
    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
