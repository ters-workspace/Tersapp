package org.example.tears;

import org.example.tears.Config.ConfigurationSecurity;
import org.example.tears.Controller.WalletController;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Repository.UserRepository;
import org.example.tears.Service.AuthService;
import org.example.tears.Service.PaymentIntentService;
import org.example.tears.Service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** صلاحيات مسارات المحفظة: الإيداع التجريبي للأدمن فقط، وباقي المحفظة للعميل فقط. */
@WebMvcTest(controllers = WalletController.class)
@Import(ConfigurationSecurity.class)
class WalletEndpointsSecurityTest {

    private static final String BASE = "/api/v1/tears/wallet";

    @Autowired MockMvc mvc;

    @MockBean WalletService walletService;
    @MockBean AuthService authService;
    @MockBean PaymentIntentService paymentIntentService;
    @MockBean JwtUtil jwtUtil;
    @MockBean UserRepository userRepository;

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotUseTheTestDeposit() throws Exception {
        mvc.perform(post(BASE + "/deposit/test").param("amount", "100000").with(csrf()))
                .andExpect(status().isForbidden());
        verify(walletService, never()).deposit(any(), anyInt());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotUseTheTestDepositOrCustomerWallet() throws Exception {
        mvc.perform(post(BASE + "/deposit/test").param("amount", "100").with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/me")).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/final/5").with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(walletService, paymentIntentService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachTheTestDepositButNotCustomerPayments() throws Exception {
        int code = mvc.perform(post(BASE + "/deposit/test").param("amount", "100").with(csrf()))
                .andReturn().getResponse().getStatus();
        assertNotEquals(403, code);
        mvc.perform(post(BASE + "/initial").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(paymentIntentService);
    }

    @Test
    void anonymousIsRejected() throws Exception {
        int code = mvc.perform(get(BASE + "/me")).andReturn().getResponse().getStatus();
        assertNotEquals(200, code);
        verifyNoInteractions(walletService);
    }
}
