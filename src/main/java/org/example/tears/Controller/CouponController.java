package org.example.tears.Controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.AdminCouponCustomerDto;
import org.example.tears.DTO.CustomerCouponDto;
import org.example.tears.Enums.CouponWithdrawalStatus;
import org.example.tears.InpDTO.CouponBalanceTransferRequest;
import org.example.tears.InpDTO.CouponWithdrawalCreateRequest;
import org.example.tears.InpDTO.CouponWithdrawalDecisionRequest;
import org.example.tears.InpDTO.CreateCouponRequest;
import org.example.tears.InpDTO.UpdateCouponRequest;
import org.example.tears.InpDTO.ValidateCouponDto;
import org.example.tears.Model.Coupon;
import org.example.tears.Model.Customer;
import org.example.tears.Model.User;
import org.example.tears.OutDTO.PricingResponse;
import org.example.tears.Repository.CustomerRepository;
import org.example.tears.Service.CouponBalanceService;
import org.example.tears.Service.CouponService;
import org.example.tears.Service.PricingCalculationService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * الكوبونات. لم تعد مفتوحة للجميع:
 * - عمليات الإدارة: ADMIN فقط (@PreAuthorize + قاعدة /coupons/admin/** في SecurityConfig).
 * - عمليات العميل: CUSTOMER فقط، ومرتبطة دائمًا بالمستخدم الحالي (لا يُقبل customerId من الطلب).
 * - بدون توكن = 401، بدور غير مسموح = 403.
 */
@RestController
@RequestMapping("/api/v1/tears/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;
    private final CouponBalanceService couponBalanceService;
    private final PricingCalculationService pricingCalculationService;
    private final CustomerRepository customerRepository;

    // =====================================================
    // الإدارة (ADMIN)
    // =====================================================

    @PostMapping("/new")
    @PreAuthorize("hasRole('ADMIN')")
    public Coupon create(@RequestBody CreateCouponRequest dto) {
        return couponService.create(dto);
    }

    @PatchMapping("/update/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Coupon update(
            @PathVariable Integer id,
            @RequestBody UpdateCouponRequest dto
    ) {
        return couponService.update(id, dto);
    }

    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Coupon> getAll() {
        return couponService.getAll();
    }

    @GetMapping("/admin/stats")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse getCouponStats() {

        return new ApiResponse(
                true,
                "تم جلب إحصائيات الكوبونات",
                couponService.getCouponStats()
        );
    }

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse getAllCouponsForAdmin() {

        return new ApiResponse(
                true,
                "تم جلب الكوبونات",
                couponService.getAllForAdmin()
        );
    }

    @GetMapping("/admin/search")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse searchCoupons(
            @RequestParam(required = false)
            String search
    ) {

        return new ApiResponse(
                true,
                "تم البحث في الكوبونات",
                couponService.searchForAdmin(search)
        );
    }

    @PutMapping("/disable/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Coupon disableCoupon(@PathVariable Integer id) {
        return couponService.disableCoupon(id);
    }

    @PutMapping("/enable/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Coupon enableCoupon(@PathVariable Integer id) {
        return couponService.enableCoupon(id);
    }

    @DeleteMapping("/delete/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> delete(@PathVariable Integer id) {
        couponService.deleteCoupon(id);
        return ResponseEntity.ok("تم حذف الكوبون بنجاح");
    }

    @GetMapping("/admin/customers")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminCouponCustomerDto>>
    getCustomersForCouponSelection() {

        return ResponseEntity.ok(
                customerRepository.findAllCustomersForCouponSelection()
        );
    }

    // استخدامات كوبون مرتبطة بأرقام الطلبات (KAN-137)
    @GetMapping("/admin/{couponId}/usages")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse getCouponUsages(
            @PathVariable Integer couponId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return new ApiResponse(true, "تم جلب استخدامات الكوبون",
                pageBody(couponService.getUsagesForAdmin(couponId, page, size)));
    }

    // رصيد عميل وحركاته (KAN-138)
    @GetMapping("/admin/customers/{customerId}/balance")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse getCustomerBalance(@PathVariable Integer customerId) {
        return new ApiResponse(true, "تم جلب رصيد العميل",
                couponBalanceService.adminCustomerBalance(customerId));
    }

    @GetMapping("/admin/customers/{customerId}/balance/transactions")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse getCustomerBalanceTransactions(
            @PathVariable Integer customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return new ApiResponse(true, "تم جلب حركات الرصيد",
                pageBody(couponBalanceService.adminCustomerTransactions(customerId, page, size)));
    }

    // طلبات السحب (KAN-134)
    @GetMapping("/admin/withdrawals")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse getWithdrawals(
            @RequestParam(required = false) CouponWithdrawalStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return new ApiResponse(true, "تم جلب طلبات السحب",
                pageBody(couponBalanceService.adminWithdrawals(status, page, size)));
    }

    @PutMapping("/admin/withdrawals/{withdrawalId}/paid")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse markWithdrawalPaid(
            @PathVariable Integer withdrawalId,
            @Valid @RequestBody CouponWithdrawalDecisionRequest dto,
            @AuthenticationPrincipal User admin
    ) {
        return new ApiResponse(true, "تم تأكيد تحويل مبلغ السحب",
                couponBalanceService.markPaid(withdrawalId, dto, admin));
    }

    @PutMapping("/admin/withdrawals/{withdrawalId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse rejectWithdrawal(
            @PathVariable Integer withdrawalId,
            @Valid @RequestBody CouponWithdrawalDecisionRequest dto,
            @AuthenticationPrincipal User admin
    ) {
        return new ApiResponse(true, "تم رفض طلب السحب وإرجاع المبلغ للرصيد",
                couponBalanceService.reject(withdrawalId, dto, admin));
    }

    // =====================================================
    // العميل (CUSTOMER) — دائمًا على المستخدم الحالي فقط
    // =====================================================

    @PostMapping("/validate")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<PricingResponse> validate(
            @RequestBody ValidateCouponDto dto,
            @AuthenticationPrincipal User user
    ) {

        PricingResponse response =
                pricingCalculationService.calculateFinal(
                        dto.getServiceOption(),
                        dto.getHydraulicTruck(),
                        dto.getCouponCode(),
                        currentCustomer(user)
                );

        return ResponseEntity.ok(response);
    }

    @GetMapping("/customer/coupons")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<CustomerCouponDto> getMyCoupons(
            @AuthenticationPrincipal User user
    ) {
        return couponService.getCustomerValidCoupons(
                currentCustomer(user)
        );
    }

    // الكوبونات التي أملكها (تسويق / أصدقاء وعائلة) وما كسبته منها
    @GetMapping("/customer/owned")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse getMyOwnedCoupons(@AuthenticationPrincipal User user) {
        return new ApiResponse(true, "تم جلب كوبوناتك",
                couponService.getOwnedCoupons(currentCustomer(user)));
    }

    @GetMapping("/customer/balance")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse getMyBalance(@AuthenticationPrincipal User user) {
        return new ApiResponse(true, "تم جلب رصيد الكوبونات",
                couponBalanceService.getBalance(currentCustomer(user)));
    }

    @GetMapping("/customer/balance/transactions")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse getMyBalanceTransactions(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return new ApiResponse(true, "تم جلب حركات رصيد الكوبونات",
                pageBody(couponBalanceService.getTransactions(currentCustomer(user), page, size)));
    }

    // استخدام الرصيد داخل التطبيق: تحويله للمحفظة (التسويق والأصدقاء والعائلة)
    @PostMapping("/customer/balance/transfer-to-wallet")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse transferToWallet(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CouponBalanceTransferRequest dto
    ) {
        currentCustomer(user);
        return new ApiResponse(true, "تم تحويل الرصيد إلى المحفظة",
                couponBalanceService.transferToWallet(user, dto));
    }

    // طلب سحب: رصيد التسويق فقط
    @PostMapping("/customer/withdrawals")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse requestWithdrawal(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CouponWithdrawalCreateRequest dto
    ) {
        currentCustomer(user);
        return new ApiResponse(true, "تم إرسال طلب السحب",
                couponBalanceService.requestWithdrawal(user, dto));
    }

    @GetMapping("/customer/withdrawals")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse getMyWithdrawals(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return new ApiResponse(true, "تم جلب طلبات السحب",
                pageBody(couponBalanceService.myWithdrawals(currentCustomer(user), page, size)));
    }

    // =====================================================

    private static Customer currentCustomer(User user) {
        if (user == null || user.getCustomer() == null) {
            throw new ApiException("هذه العملية للعملاء فقط", 403);
        }
        return user.getCustomer();
    }

    static Map<String, Object> pageBody(Page<?> page) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", page.getContent());
        body.put("page", page.getNumber());
        body.put("size", page.getSize());
        body.put("totalElements", page.getTotalElements());
        body.put("totalPages", page.getTotalPages());
        body.put("hasNext", page.hasNext());
        return body;
    }
}
