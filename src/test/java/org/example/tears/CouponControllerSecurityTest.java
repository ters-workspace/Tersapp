package org.example.tears;

import org.example.tears.Config.ConfigurationSecurity;
import org.example.tears.Controller.CouponController;
import org.example.tears.Enums.UserRole;
import org.example.tears.Model.Customer;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Model.User;
import org.example.tears.Repository.CustomerRepository;
import org.example.tears.Repository.UserRepository;
import org.example.tears.Service.CouponBalanceService;
import org.example.tears.Service.CouponService;
import org.example.tears.Service.PricingCalculationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** صلاحيات الكوبونات: 401 بدون تسجيل دخول، 403 للدور غير المسموح، والعميل على بياناته فقط. */
@WebMvcTest(controllers = CouponController.class)
@Import(ConfigurationSecurity.class)
class CouponControllerSecurityTest {

    private static final String BASE = "/api/v1/tears/coupons";

    @Autowired MockMvc mvc;

    @MockBean CouponService couponService;
    @MockBean CouponBalanceService couponBalanceService;
    @MockBean PricingCalculationService pricingCalculationService;
    @MockBean CustomerRepository customerRepository;
    @MockBean JwtUtil jwtUtil;
    @MockBean UserRepository userRepository;

    private static final String COUPON_JSON = "{\"code\":\"NEW10\",\"discountPercentage\":10}";

    @Test
    void unauthenticatedGets401() throws Exception {
        mvc.perform(get(BASE + "/admin/all"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHENTICATED"));
        mvc.perform(get(BASE + "/customer/coupons")).andExpect(status().isUnauthorized());
        mvc.perform(post(BASE + "/validate").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        verifyNoInteractions(couponService, couponBalanceService, pricingCalculationService);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotCreateEditDeleteOrListCoupons() throws Exception {
        mvc.perform(post(BASE + "/new").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(COUPON_JSON))
                .andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/update/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(COUPON_JSON))
                .andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/disable/1").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(delete(BASE + "/delete/1").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/all")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/admin/all")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/admin/withdrawals")).andExpect(status().isForbidden());
        verifyNoInteractions(couponService, couponBalanceService);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReadAnotherCustomersBalance() throws Exception {
        mvc.perform(get(BASE + "/admin/customers/99/balance")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/admin/customers/99/balance/transactions")).andExpect(status().isForbidden());
        verifyNoInteractions(couponBalanceService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotManageCoupons() throws Exception {
        mvc.perform(post(BASE + "/new").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(COUPON_JSON))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/customer/balance")).andExpect(status().isForbidden());
        verifyNoInteractions(couponService, couponBalanceService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminManagesCouponsButNotCustomerWallet() throws Exception {
        mvc.perform(post(BASE + "/new").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(COUPON_JSON))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/admin/customers/99/balance")).andExpect(status().isOk());
        verify(couponService).create(any());
        verify(couponBalanceService).adminCustomerBalance(99);

        mvc.perform(get(BASE + "/customer/balance")).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/customer/withdrawals").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
    }

    @Test
    void customerBalanceIsAlwaysTheLoggedInCustomer() throws Exception {
        Customer customer = new Customer();
        customer.setId(10);
        User user = new User();
        user.setId(7);
        user.setRole(UserRole.CUSTOMER);
        user.setCustomer(customer);
        var auth = new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        // معامل customerId في الطلب يُتجاهل: لا يوجد مسار عميل يقبل معرّف عميل آخر
        mvc.perform(get(BASE + "/customer/balance").param("customerId", "99").with(authentication(auth)))
                .andExpect(status().isOk());

        verify(couponBalanceService).getBalance(customer);
        verify(couponBalanceService, never()).adminCustomerBalance(any());
    }

    @Test
    void customerWithdrawalValidatesBodyWithClearMessage() throws Exception {
        Customer customer = new Customer();
        customer.setId(10);
        User user = new User();
        user.setId(7);
        user.setRole(UserRole.CUSTOMER);
        user.setCustomer(customer);
        var auth = new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        mvc.perform(post(BASE + "/customer/withdrawals").with(csrf()).with(authentication(auth))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1000,\"iban\":\"123\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(couponBalanceService);
    }
}
