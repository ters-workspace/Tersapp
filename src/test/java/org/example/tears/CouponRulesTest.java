package org.example.tears;

import org.example.tears.Api.ApiException;
import org.example.tears.Enums.*;
import org.example.tears.InpDTO.CouponWithdrawalCreateRequest;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.example.tears.Service.CouponBalanceService;
import org.example.tears.Service.CouponService;
import org.example.tears.Service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** قواعد الكوبونات: المراحل، الاستخدام لمرة واحدة، منع التكرار من webhook، السحب، والعمولة. */
class CouponRulesTest {

    private CouponRepository couponRepository;
    private CouponUsageRepository usageRepository;
    private CouponService couponService;

    private CouponBalanceTransactionRepository txRepo;
    private CouponWithdrawalRequestRepository withdrawalRepo;
    private CouponBalanceService balanceService;

    private Customer customer;
    private CarServiceRequest request;

    @BeforeEach
    void setUp() {
        couponRepository = mock(CouponRepository.class);
        usageRepository = mock(CouponUsageRepository.class);
        couponService = new CouponService(couponRepository, usageRepository, mock(CarServiceRequestRepository.class));
        when(usageRepository.save(any(CouponUsage.class))).thenAnswer(inv -> {
            CouponUsage usage = inv.getArgument(0);
            usage.setId(100);
            return usage;
        });

        txRepo = mock(CouponBalanceTransactionRepository.class);
        withdrawalRepo = mock(CouponWithdrawalRequestRepository.class);
        balanceService = new CouponBalanceService(txRepo, withdrawalRepo,
                mock(CustomerRepository.class), mock(WalletService.class));

        customer = customer(10);
        request = new CarServiceRequest();
        request.setId(55);
    }

    private static Customer customer(int id) {
        Customer c = new Customer();
        c.setId(id);
        return c;
    }

    private Coupon coupon(int id, String code, CouponStage stage) {
        Coupon coupon = new Coupon();
        coupon.setId(id);
        coupon.setCode(code);
        coupon.setActive(true);
        coupon.setDiscountPercentage(10);
        coupon.setServiceOption(ServiceOption.ALL);
        coupon.setCustomerType(CouponCustomerType.ALL_CUSTOMERS);
        coupon.setApplicableStage(stage);
        coupon.setExpiryDate(LocalDate.now().plusDays(5));
        when(couponRepository.findByCodeIgnoreCase(code)).thenReturn(Optional.of(coupon));
        return coupon;
    }

    // ---------- الدفعتان المستقلتان ----------

    @Test
    void reportCouponIsRejectedOnInitialServicePaymentAndViceVersa() {
        coupon(1, "REPORT10", CouponStage.REPORT);
        coupon(2, "SERVICE10", CouponStage.SERVICE);

        ApiException onService = assertThrows(ApiException.class, () ->
                couponService.validate("REPORT10", 200.0, ServiceOption.ALL, customer, CouponStage.SERVICE));
        assertEquals("هذا الكوبون للتقرير بعد صدوره، وليس لسعر الخدمة الأولية", onService.getMessage());

        ApiException onReport = assertThrows(ApiException.class, () ->
                couponService.validate("SERVICE10", 200.0, ServiceOption.ALL, customer, CouponStage.REPORT));
        assertEquals("هذا الكوبون لسعر الخدمة الأولية فقط، ولا يشمل بنود التقرير", onReport.getMessage());
    }

    @Test
    void differentCouponsOnInitialAndFinalPaymentsOfSameRequestAreBothRecorded() {
        Coupon first = coupon(1, "SERVICE10", CouponStage.SERVICE);
        Coupon second = coupon(2, "REPORT10", CouponStage.REPORT);

        assertNotNull(couponService.validate("SERVICE10", 200.0, ServiceOption.ALL, customer, CouponStage.SERVICE));
        assertNotNull(couponService.validate("REPORT10", 200.0, ServiceOption.ALL, customer, CouponStage.REPORT));

        couponService.recordPaidUsage(first, customer, request, CouponStage.SERVICE, "INTENT:1", 20.0, 180.0);
        couponService.recordPaidUsage(second, customer, request, CouponStage.REPORT, "INTENT:2", 20.0, 180.0);

        ArgumentCaptor<CouponUsage> usages = ArgumentCaptor.forClass(CouponUsage.class);
        verify(usageRepository, times(2)).save(usages.capture());
        assertEquals(List.of(CouponStage.SERVICE, CouponStage.REPORT),
                usages.getAllValues().stream().map(CouponUsage::getPaymentStage).toList());
        assertTrue(usages.getAllValues().stream().allMatch(u -> u.getRequest() == request));
    }

    @Test
    void repeatedWebhookForSamePaymentDoesNotRepeatUsageOrCounter() {
        Coupon coupon = coupon(1, "SAVE", CouponStage.BOTH);
        when(usageRepository.existsByPaymentRef("INTENT:9")).thenReturn(false, true);
        when(usageRepository.countByCouponId(1)).thenReturn(1L);

        assertNotNull(couponService.recordPaidUsage("SAVE", customer, request, CouponStage.REPORT, "INTENT:9", 5.0, 95.0));
        assertNull(couponService.recordPaidUsage("SAVE", customer, request, CouponStage.REPORT, "INTENT:9", 5.0, 95.0));

        verify(usageRepository, times(1)).save(any(CouponUsage.class));
        verify(couponRepository, times(1)).save(coupon);
        assertEquals(1, coupon.getUsedCount());
    }

    // ---------- الكوبون الشخصي ----------

    @Test
    void personalCouponCannotBeUsedTwice() {
        Coupon personal = coupon(3, "MINE", CouponStage.SERVICE);
        personal.setCouponType(CouponType.PERSONAL);
        personal.setOneTimePerUser(true);
        personal.setEligibleCustomers(Set.of(customer));
        when(usageRepository.existsByCouponIdAndCustomerId(3, 10)).thenReturn(true);

        ApiException e = assertThrows(ApiException.class, () ->
                couponService.validate("MINE", 200.0, ServiceOption.ALL, customer, CouponStage.SERVICE));
        assertEquals("تم استخدام هذا الكوبون مسبقًا", e.getMessage());
    }

    @Test
    void personalCouponIsOnlyForItsCustomer() {
        Coupon personal = coupon(3, "MINE", CouponStage.SERVICE);
        personal.setCouponType(CouponType.PERSONAL);
        personal.setOneTimePerUser(true);
        personal.setEligibleCustomers(Set.of(customer(99)));

        ApiException e = assertThrows(ApiException.class, () ->
                couponService.validate("MINE", 200.0, ServiceOption.ALL, customer, CouponStage.SERVICE));
        assertEquals("هذا الكوبون غير مخصص لحسابك", e.getMessage());
    }

    // ---------- العمولة ----------

    @Test
    void ownerCannotUseOwnMarketingCoupon() {
        Coupon marketing = coupon(4, "MKT", CouponStage.BOTH);
        marketing.setCouponType(CouponType.MARKETING);
        marketing.setOwner(customer);

        ApiException e = assertThrows(ApiException.class, () ->
                couponService.validate("MKT", 200.0, ServiceOption.ALL, customer, CouponStage.SERVICE));
        assertEquals("لا يمكنك استخدام كوبون تملكه", e.getMessage());
    }

    @Test
    void ownerEarnsCommissionOncePerUsage() {
        Coupon marketing = coupon(4, "MKT", CouponStage.BOTH);
        marketing.setCouponType(CouponType.MARKETING);
        marketing.setOwner(customer(20));
        marketing.setRewardType(CouponRewardType.PERCENTAGE);
        marketing.setRewardValue(10.0);
        CouponUsage usage = new CouponUsage();
        usage.setId(100);
        usage.setCoupon(marketing);
        usage.setCustomer(customer);
        usage.setPaidAmount(200.0);
        when(txRepo.existsByReference("EARN:USAGE:100")).thenReturn(false, true);
        when(txRepo.save(any(CouponBalanceTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        CouponBalanceTransaction tx = balanceService.earnForUsage(usage);
        assertNotNull(tx);
        assertEquals(2000, tx.getAmountHalalah());
        assertEquals(CouponType.MARKETING, tx.getBalanceKind());
        assertNull(balanceService.earnForUsage(usage));
        verify(txRepo, times(1)).save(any());
    }

    // ---------- السحب ----------

    @Test
    void friendsAndFamilyBalanceCannotBeWithdrawn() {
        User user = new User();
        user.setId(7);
        user.setCustomer(customer);
        CouponWithdrawalCreateRequest dto = new CouponWithdrawalCreateRequest();
        dto.setBalanceKind(CouponType.FRIENDS_FAMILY);
        dto.setAmount(1000);
        dto.setIban("SA0000000000000000000000");

        ApiException e = assertThrows(ApiException.class, () -> balanceService.requestWithdrawal(user, dto));
        assertEquals("رصيد كوبون الأصدقاء والعائلة للاستخدام داخل التطبيق فقط ولا يمكن سحبه", e.getMessage());
        verifyNoInteractions(withdrawalRepo);
        verify(txRepo, never()).save(any());
    }

    // ---------- KAN-109 ----------

    @Test
    void manuallyDisabledCouponIsNotReactivatedByScheduler() {
        Coupon coupon = coupon(5, "OFF", CouponStage.BOTH);
        when(couponRepository.findById(5)).thenReturn(Optional.of(coupon));
        when(couponRepository.save(coupon)).thenReturn(coupon);

        couponService.disableCoupon(5);

        assertFalse(coupon.isActive());
        assertFalse(coupon.isAutoActivationPending());
    }
}
