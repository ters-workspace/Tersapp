package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.CouponListDto;
import org.example.tears.DTO.CouponStatsDto;
import org.example.tears.DTO.CouponUsageReportDto;
import org.example.tears.DTO.CustomerCouponDto;
import org.example.tears.DTO.OwnedCouponDto;
import org.example.tears.Enums.*;
import org.example.tears.InpDTO.CreateCouponRequest;
import org.example.tears.InpDTO.UpdateCouponRequest;
import org.example.tears.Model.*;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.CouponBalanceTransactionRepository;
import org.example.tears.Repository.CouponRepository;
import org.example.tears.Repository.CouponUsageRepository;
import org.example.tears.Repository.CustomerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class CouponService {

    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");

    static final String STAGE_REPORT_ONLY =
            "هذا الكوبون للتقرير بعد صدوره، وليس لسعر الخدمة الأولية";
    static final String STAGE_SERVICE_ONLY =
            "هذا الكوبون لسعر الخدمة الأولية فقط، ولا يشمل بنود التقرير";
    static final String OWN_COUPON =
            "لا يمكنك استخدام كوبون تملكه";

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;
    private final CarServiceRequestRepository carServiceRequestRepository;

    // حقول بالحقن (وليست في المُنشئ) حتى تبقى الاختبارات التي تبني الخدمة يدويًا كما هي
    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    @Lazy
    private CouponBalanceService balanceService;

    @Autowired
    private CouponBalanceTransactionRepository balanceTransactionRepository;

    @Autowired
    @Lazy
    private NotificationService notificationService;

    // =========================
    // Create Coupon
    // =========================

    @Transactional
    public Coupon create(CreateCouponRequest dto) {

        if (dto.getCode() == null || dto.getCode().isBlank()) {
            throw new ApiException("لايمكن ترك كوبون الخصم فارغا");
        }

        if (couponRepository.findByCodeIgnoreCase(dto.getCode().trim()).isPresent()) {
            throw new ApiException("الكوبون موجود مسبقًا");
        }

        Coupon coupon = new Coupon();

        coupon.setCode(dto.getCode().trim().toUpperCase());
        coupon.setActive(true);
        coupon.setTitle(dto.getTitle());
        coupon.setDescription(dto.getDescription());
        coupon.setDiscountPercentage(dto.getDiscountPercentage());
        coupon.setFixedDiscount(dto.getFixedDiscount());
        coupon.setUsageLimit(dto.getUsageLimit());
        coupon.setMinimumOrderPrice(dto.getMinimumOrderPrice());
        coupon.setMaxDiscountAmount(dto.getMaxDiscountAmount());
        coupon.setExpiryDate(dto.getExpiryDate());
        coupon.setServiceOption(dto.getServiceOption());

        coupon.setCustomerType(
                dto.getCustomerType() != null
                        ? dto.getCustomerType()
                        : CouponCustomerType.ALL_CUSTOMERS
        );

        coupon.setOneTimePerUser(
                Boolean.TRUE.equals(dto.getOneTimePerUser())
        );

        // KAN-133..136 + KAN-140
        coupon.setCouponType(dto.getCouponType() == null ? CouponType.GENERAL : dto.getCouponType());
        coupon.setApplicableStage(dto.getApplicableStage() == null ? CouponStage.BOTH : dto.getApplicableStage());
        coupon.setRewardType(dto.getRewardType());
        coupon.setRewardValue(dto.getRewardValue());
        coupon.setOwner(resolveOwner(dto.getOwnerCustomerId()));
        coupon.setEligibleCustomers(resolveCustomers(dto.getEligibleCustomerIds()));
        applyTypeRules(coupon);

        LocalDateTime now = TimeUtil.now();

        coupon.setCreatedAt(now);

        // KAN-109: تاريخ التفعيل
        if (dto.getActivationDate() == null ||
                !dto.getActivationDate().isAfter(now)) {

            coupon.setActivationDate(now);
            coupon.setActive(true);
            coupon.setAutoActivationPending(false);

        } else {

            coupon.setActivationDate(dto.getActivationDate());
            coupon.setActive(false);
            coupon.setAutoActivationPending(true);
        }

        Coupon saved = couponRepository.save(coupon);
        if (saved.isActive()) {
            notifyEligibleCustomers(saved);
        }
        return saved;
    }

    // =========================
    // Update Coupon
    // =========================

    @Transactional
    public Coupon update(Integer id, UpdateCouponRequest dto) {

        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new ApiException("الكوبون غير موجود", 404));

        if (dto.getDiscountPercentage() != null) {
            coupon.setDiscountPercentage(dto.getDiscountPercentage());
        }

        if (dto.getTitle() != null) {
            coupon.setTitle(dto.getTitle());
        }

        if (dto.getDescription() != null) {
            coupon.setDescription(dto.getDescription());
        }

        if (dto.getCode() != null) {
            String code = dto.getCode().trim().toUpperCase();
            couponRepository.findByCodeIgnoreCase(code)
                    .filter(other -> !other.getId().equals(coupon.getId()))
                    .ifPresent(other -> {
                        throw new ApiException("الكوبون موجود مسبقًا");
                    });
            coupon.setCode(code);
        }

        if (dto.getServiceOption() != null) {
            coupon.setServiceOption(dto.getServiceOption());
        }

        if (dto.getFixedDiscount() != null) {
            coupon.setFixedDiscount(dto.getFixedDiscount());
        }

        if (dto.getUsageLimit() != null) {
            coupon.setUsageLimit(dto.getUsageLimit());
        }

        if (dto.getMinimumOrderPrice() != null) {
            coupon.setMinimumOrderPrice(dto.getMinimumOrderPrice());
        }

        if (dto.getMaxDiscountAmount() != null) {
            coupon.setMaxDiscountAmount(dto.getMaxDiscountAmount());
        }

        if (dto.getExpiryDate() != null) {
            coupon.setExpiryDate(dto.getExpiryDate());
        }

        if (dto.getCustomerType() != null) {
            coupon.setCustomerType(dto.getCustomerType());
        }

        if (dto.getOneTimePerUser() != null) {
            coupon.setOneTimePerUser(dto.getOneTimePerUser());
        }

        if (dto.getCouponType() != null) {
            coupon.setCouponType(dto.getCouponType());
        }

        if (dto.getApplicableStage() != null) {
            coupon.setApplicableStage(dto.getApplicableStage());
        }

        if (dto.getOwnerCustomerId() != null) {
            coupon.setOwner(resolveOwner(dto.getOwnerCustomerId()));
        }

        if (dto.getRewardType() != null) {
            coupon.setRewardType(dto.getRewardType());
        }

        if (dto.getRewardValue() != null) {
            coupon.setRewardValue(dto.getRewardValue());
        }

        Set<Integer> previousEligible = new HashSet<>(coupon.eligibleCustomerIds());
        if (dto.getEligibleCustomerIds() != null) {
            coupon.setEligibleCustomers(resolveCustomers(dto.getEligibleCustomerIds()));
        }

        applyTypeRules(coupon);

        if (dto.getActivationDate() != null) {

            coupon.setActivationDate(dto.getActivationDate());

            boolean activeNow = !dto.getActivationDate().isAfter(TimeUtil.now());
            coupon.setActive(activeNow);
            coupon.setAutoActivationPending(!activeNow);
        }
        coupon.setUpdatedAt(TimeUtil.now());

        Coupon saved = couponRepository.save(coupon);
        if (saved.isActive()) {
            // العملاء الخاصون الجدد فقط (المفتاح يمنع التكرار لمن سبق إشعاره)
            if (!new HashSet<>(saved.eligibleCustomerIds()).equals(previousEligible)) {
                notifyEligibleCustomers(saved);
            }
        }
        return saved;
    }

    /**
     * قواعد الأنواع (KAN-133..136):
     * - التسويق / الأصدقاء والعائلة: صاحب وعمولة إلزامية.
     * - الشخصي: عميل محدد، ولمرة واحدة، ومرحلة واحدة فقط (خدمة أو تقرير).
     */
    void applyTypeRules(Coupon coupon) {
        CouponType type = coupon.effectiveType();

        if (coupon.getDiscountPercentage() == null && coupon.getFixedDiscount() == null) {
            throw new ApiException("حدد نسبة الخصم أو الخصم الثابت");
        }

        if (type.earnsBalance()) {
            if (coupon.getOwner() == null) {
                throw new ApiException("حدد صاحب الكوبون (ownerCustomerId)");
            }
            if (coupon.getRewardType() == null || coupon.getRewardValue() == null
                    || coupon.getRewardValue() <= 0) {
                throw new ApiException("حدد عمولة صاحب الكوبون (rewardType و rewardValue)");
            }
            if (coupon.getRewardType() == CouponRewardType.PERCENTAGE && coupon.getRewardValue() > 100) {
                throw new ApiException("نسبة العمولة لا يمكن أن تتجاوز 100%");
            }
        } else if (coupon.getOwner() != null || coupon.getRewardType() != null) {
            throw new ApiException("صاحب الكوبون والعمولة لكوبونات التسويق والأصدقاء والعائلة فقط");
        }

        if (type == CouponType.PERSONAL) {
            if (coupon.getEligibleCustomers() == null || coupon.getEligibleCustomers().isEmpty()) {
                throw new ApiException("الكوبون الشخصي يحتاج عميلًا محددًا (eligibleCustomerIds)");
            }
            if (coupon.effectiveStage() == CouponStage.BOTH) {
                throw new ApiException("الكوبون الشخصي لمرحلة واحدة: SERVICE (الخدمة) أو REPORT (التقرير)");
            }
            coupon.setOneTimePerUser(true);
        }
    }

    private Customer resolveOwner(Integer ownerCustomerId) {
        if (ownerCustomerId == null) {
            return null;
        }
        return customerRepository.findById(ownerCustomerId)
                .orElseThrow(() -> new ApiException("صاحب الكوبون غير موجود", 404));
    }

    private Set<Customer> resolveCustomers(List<Integer> ids) {
        Set<Customer> result = new HashSet<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        Set<Integer> unique = new HashSet<>(ids);
        unique.remove(null);
        List<Customer> found = customerRepository.findAllById(unique);
        if (found.size() != unique.size()) {
            throw new ApiException("بعض العملاء المحددين غير موجودين", 404);
        }
        result.addAll(found);
        return result;
    }

    // =========================
    // Validate Coupon
    // =========================

    public Coupon validate(
            String code,
            Double total,
            ServiceOption option,
            Customer customer
    ) {
        return validate(code, total, option, customer, null);
    }

    /**
     * التحقق من الكوبون لدفعة محددة: stage = SERVICE للدفعة الأولية، REPORT لدفعة التقرير،
     * null = بدون تقييد بالمرحلة.
     */
    public Coupon validate(
            String code,
            Double total,
            ServiceOption option,
            Customer customer,
            CouponStage stage
    ) {

        if (code == null || code.isBlank()) {
            throw new ApiException("الكوبون غير موجود");
        }

        Coupon coupon = couponRepository.findByCodeIgnoreCase(code.trim())
                .orElseThrow(() ->
                        new ApiException("الكوبون غير موجود")
                );

        // Active
        if (!coupon.isActive()) {
            throw new ApiException("الكوبون غير متاح");
        }

        if (coupon.getActivationDate() != null
                && coupon.getActivationDate().isAfter(TimeUtil.now())) {
            throw new ApiException("لم يبدأ تفعيل هذا الكوبون بعد");
        }

        // صاحب كوبون التسويق / الأصدقاء والعائلة لا يستخدم كوبونه
        if (coupon.getOwner() != null && customer != null && customer.getId() != null
                && customer.getId().equals(coupon.getOwner().getId())) {
            throw new ApiException(OWN_COUPON);
        }

        // Customer Type
        if (!isCustomerEligible(coupon, customer)) {
            throw new ApiException(
                    "هذا الكوبون غير متاح لفئة العملاء الخاصة بك"
            );
        }

        // KAN-140: العملاء الخاصون
        if (!isTargetedTo(coupon, customer)) {
            throw new ApiException("هذا الكوبون غير مخصص لحسابك");
        }

        // Expiry
        if (coupon.getExpiryDate() != null &&
                coupon.getExpiryDate().isBefore(LocalDate.now(RIYADH))) {

            throw new ApiException("الكوبون منتهي");
        }

        // Service
        if (!isServiceApplicable(coupon, option)) {
            throw new ApiException(
                    "هذا الكوبون لا ينطبق على هذه الخدمة"
            );
        }

        // KAN-136 / KAN-139: خصم الخدمة منفصل عن خصم التقرير
        if (stage != null && !coupon.effectiveStage().allows(stage)) {
            throw new ApiException(stage == CouponStage.SERVICE ? STAGE_REPORT_ONLY : STAGE_SERVICE_ONLY);
        }

        // Minimum Order
        if (coupon.getMinimumOrderPrice() != null &&
                (total == null || total < coupon.getMinimumOrderPrice())) {

            throw new ApiException(
                    "لم يصل الحد الادنى للمبلغ"
            );
        }

        // Global Usage Limit
        if (coupon.getUsageLimit() != null) {

            long usedCount =
                    couponUsageRepository.countByCouponId(
                            coupon.getId()
                    );

            if (usedCount >= coupon.getUsageLimit()) {
                throw new ApiException(
                        "انتهت استخدامات هذا الكوبون"
                );
            }
        }

        // One Time Per Customer (يشمل الكوبون الشخصي)
        if (coupon.isOneTimePerUser()) {

            if (customer == null || customer.getId() == null) {
                throw new ApiException(
                        "تعذر التحقق من استخدام الكوبون للعميل"
                );
            }

            boolean alreadyUsed =
                    couponUsageRepository.existsByCouponIdAndCustomerId(
                            coupon.getId(),
                            customer.getId()
                    );

            if (alreadyUsed) {
                throw new ApiException(
                        "تم استخدام هذا الكوبون مسبقًا"
                );
            }
        }

        return coupon;
    }

    private static boolean isTargetedTo(Coupon coupon, Customer customer) {
        if (coupon.getEligibleCustomers() == null || coupon.getEligibleCustomers().isEmpty()) {
            return true;
        }
        return customer != null && customer.getId() != null
                && coupon.getEligibleCustomers().stream()
                .anyMatch(eligible -> customer.getId().equals(eligible.getId()));
    }

    public double calculateDiscountAmount(Coupon coupon, double payableAmount) {
        if (payableAmount <= 0) return 0;
        double discount = 0;
        if (coupon.getDiscountPercentage() != null) {
            discount = payableAmount * coupon.getDiscountPercentage() / 100.0;
            if (coupon.getMaxDiscountAmount() != null) {
                discount = Math.min(discount, coupon.getMaxDiscountAmount());
            }
        }
        if (coupon.getFixedDiscount() != null) {
            discount += coupon.getFixedDiscount();
        }
        return Math.min(Math.max(discount, 0), payableAmount);
    }

    // =========================
    // Customer Eligibility
    // =========================

    private boolean isCustomerEligible(
            Coupon coupon,
            Customer customer
    ) {

        if (coupon.getCustomerType() == null ||
                coupon.getCustomerType() == CouponCustomerType.ALL_CUSTOMERS) {
            return true;
        }

        if (customer == null || customer.getId() == null) {
            return false;
        }

        boolean hasPreviousRequest =
                carServiceRequestRepository.existsByCustomer_Id(
                        customer.getId()
                );

        return switch (coupon.getCustomerType()) {

            case ALL_CUSTOMERS -> true;

            case NEW_CUSTOMERS -> !hasPreviousRequest;

            case EXISTING_CUSTOMERS -> hasPreviousRequest;
        };
    }

    // =========================
    // Service Eligibility
    // =========================

    private boolean isServiceApplicable(
            Coupon coupon,
            ServiceOption serviceOption
    ) {

        return coupon.getServiceOption() == ServiceOption.ALL
                || coupon.getServiceOption() == serviceOption;
    }

    // =========================
    // Get All Coupons
    // =========================

    public List<Coupon> getAll() {
        return couponRepository.findAll();
    }

    // =========================
    // Disable Coupon
    // =========================

    public Coupon disableCoupon(Integer id) {

        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new ApiException("غير موجود", 404));

        coupon.setActive(false);
        // KAN-109: الإيقاف اليدوي يلغي أي تفعيل مجدول (لا يعيده المجدول بعد ثانية)
        coupon.setAutoActivationPending(false);
        coupon.setUpdatedAt(TimeUtil.now());

        return couponRepository.save(coupon);
    }

    // =========================
    // Enable Coupon
    // =========================

    public Coupon enableCoupon(Integer id) {

        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new ApiException("غير موجود", 404));

        coupon.setActive(true);
        coupon.setAutoActivationPending(false);
        if (coupon.getActivationDate() == null || coupon.getActivationDate().isAfter(TimeUtil.now())) {
            coupon.setActivationDate(TimeUtil.now());
        }
        coupon.setUpdatedAt(TimeUtil.now());

        Coupon saved = couponRepository.save(coupon);
        notifyEligibleCustomers(saved);
        return saved;
    }

    // =========================
    // Get Valid Coupons For Customer
    // =========================

    public List<CustomerCouponDto> getCustomerValidCoupons(
            Customer customer
    ) {

        LocalDate today = LocalDate.now(RIYADH);
        LocalDateTime now = TimeUtil.now();

        return couponRepository.findAll()
                .stream()

                // Active
                .filter(Coupon::isActive)

                .filter(coupon -> coupon.getActivationDate() == null
                        || !coupon.getActivationDate().isAfter(now))

                // Not Expired
                .filter(coupon ->
                        coupon.getExpiryDate() == null ||
                                !coupon.getExpiryDate().isBefore(today)
                )

                // KAN-140: الكوبونات الخاصة تظهر لأصحابها المستهدفين فقط
                .filter(coupon -> isTargetedTo(coupon, customer))

                // كوبونات التسويق والأصدقاء والعائلة تُشارك من صاحبها، ولا تُعرض للجميع إلا إن خُصصت للعميل
                .filter(coupon -> !coupon.effectiveType().earnsBalance()
                        || (coupon.getEligibleCustomers() != null && !coupon.getEligibleCustomers().isEmpty()))

                // صاحب الكوبون لا يستخدمه
                .filter(coupon -> coupon.getOwner() == null || customer == null
                        || !Objects.equals(coupon.getOwner().getId(), customer.getId()))

                // Global Usage Limit
                .filter(coupon -> {

                    if (coupon.getUsageLimit() == null) {
                        return true;
                    }

                    long usedCount =
                            couponUsageRepository.countByCouponId(
                                    coupon.getId()
                            );

                    return usedCount < coupon.getUsageLimit();
                })

                // One Time Per User
                .filter(coupon -> {

                    if (!coupon.isOneTimePerUser()) {
                        return true;
                    }

                    if (customer == null || customer.getId() == null) {
                        return false;
                    }

                    return !couponUsageRepository
                            .existsByCouponIdAndCustomerId(
                                    coupon.getId(),
                                    customer.getId()
                            );
                })

                // Customer Type
                .filter(coupon ->
                        isCustomerEligible(coupon, customer)
                )

                // Map To DTO
                .map(coupon -> {

                    CustomerCouponDto dto =
                            new CustomerCouponDto();

                    dto.setId(coupon.getId());
                    dto.setCode(coupon.getCode());

                    dto.setDiscountPercentage(
                            coupon.getDiscountPercentage()
                    );

                    dto.setTitle(coupon.getTitle());

                    dto.setDescription(coupon.getDescription());

                    dto.setFixedDiscount(
                            coupon.getFixedDiscount()
                    );

                    dto.setMaxDiscountAmount(
                            coupon.getMaxDiscountAmount()
                    );

                    dto.setExpiryDate(
                            coupon.getExpiryDate()
                    );

                    dto.setServiceOption(
                            coupon.getServiceOption()
                    );

                    dto.setCouponType(coupon.effectiveType());
                    dto.setApplicableStage(coupon.effectiveStage());
                    dto.setMinimumOrderPrice(coupon.getMinimumOrderPrice());
                    dto.setOneTimePerUser(coupon.isOneTimePerUser());

                    return dto;
                })

                .toList();
    }

    // =========================
    // Record Coupon Usage (بعد نجاح الدفع فقط)
    // =========================

    /** متوافق مع الاستدعاءات القديمة: بدون مرجع دفع (لا حماية من التكرار). */
    @Transactional
    public void recordCouponUsage(
            Coupon coupon,
            Customer customer,
            CarServiceRequest request
    ) {
        recordPaidUsage(coupon, customer, request, null, null, null, null);
    }

    /**
     * يسجل استخدام الكوبون بعد نجاح الدفع (KAN-137):
     * - مرة واحدة لكل عملية دفع (paymentRef فريد): تكرار callback/webhook لا يكرر الاستخدام ولا العداد.
     * - لا يعيد التحقق من صلاحية الكوبون: الخصم مُنح والمبلغ دُفع فعلًا، وفشل التحقق هنا كان يُفشل تأكيد الدفع.
     * - يربط الاستخدام بالطلب ومرحلة الدفع، ويزيد العداد، ويسجل عمولة صاحب الكوبون، ويشعر العميل.
     */
    @Transactional
    public CouponUsage recordPaidUsage(
            String couponCode,
            Customer customer,
            CarServiceRequest request,
            CouponStage stage,
            String paymentRef,
            Double discountAmount,
            Double paidAmount
    ) {
        if (couponCode == null || couponCode.isBlank()) {
            return null;
        }
        Coupon coupon = couponRepository.findByCodeIgnoreCase(couponCode.trim()).orElse(null);
        if (coupon == null) {
            log.warn("Paid payment {} references unknown coupon {}", paymentRef, couponCode);
            return null;
        }
        return recordPaidUsage(coupon, customer, request, stage, paymentRef, discountAmount, paidAmount);
    }

    @Transactional
    public CouponUsage recordPaidUsage(
            Coupon coupon,
            Customer customer,
            CarServiceRequest request,
            CouponStage stage,
            String paymentRef,
            Double discountAmount,
            Double paidAmount
    ) {
        if (coupon == null || customer == null || request == null) {
            return null;
        }
        if (paymentRef != null && couponUsageRepository.existsByPaymentRef(paymentRef)) {
            log.info("Coupon usage already recorded for payment {}", paymentRef);
            return null;
        }

        CouponUsage usage = new CouponUsage();

        usage.setCoupon(coupon);
        usage.setCustomer(customer);
        usage.setRequest(request);
        usage.setUsedAt(TimeUtil.now());
        usage.setPaymentStage(stage);
        usage.setPaymentRef(paymentRef);
        usage.setDiscountAmount(discountAmount);
        usage.setPaidAmount(paidAmount);

        usage = couponUsageRepository.save(usage);

        // العداد = عدد الاستخدامات المسجلة فعليًا (لا يزيد مرتين لنفس الدفع)
        coupon.setUsedCount((int) couponUsageRepository.countByCouponId(coupon.getId()));

        couponRepository.save(coupon);

        if (balanceService != null) {
            balanceService.earnForUsage(usage);
        }

        notifyCouponApplied(usage);
        return usage;
    }

    // =========================
    // Coupon Statistics
    // =========================

    public CouponStatsDto getCouponStats() {

        long totalCoupons = couponRepository.count();

        long activeCoupons = couponRepository.countByActiveTrue();

        LocalDate today = LocalDate.now(RIYADH);

        LocalDate sevenDaysLater = today.plusDays(7);

        long expiringSoon =
                couponRepository
                        .countByActiveTrueAndExpiryDateGreaterThanEqualAndExpiryDateLessThanEqual(
                                today,
                                sevenDaysLater
                        );

        return new CouponStatsDto(
                totalCoupons,
                activeCoupons,
                expiringSoon
        );
    }

    // =========================
    // Convert Coupon To Admin DTO
    // =========================

    private CouponListDto toCouponListDto(Coupon coupon) {

        CouponListDto dto = new CouponListDto();

        dto.setId(coupon.getId());

        dto.setCode(coupon.getCode());

        // Discount Type And Value
        if (coupon.getDiscountPercentage() != null) {

            dto.setDiscountType("PERCENTAGE");

            dto.setDiscountValue(
                    coupon.getDiscountPercentage() + "%"
            );

        } else if (coupon.getFixedDiscount() != null) {

            dto.setDiscountType("FIXED");

            dto.setDiscountValue(
                    coupon.getFixedDiscount() + " SAR"
            );

        } else {

            dto.setDiscountType("UNKNOWN");

            dto.setDiscountValue("0");
        }

        dto.setUsedCount(
                coupon.getUsedCount() == null
                        ? 0
                        : coupon.getUsedCount()
        );

        dto.setUsageLimit(coupon.getUsageLimit());

        dto.setExpiryDate(coupon.getExpiryDate());

        dto.setActive(coupon.isActive());

        dto.setCustomerType(coupon.getCustomerType());

        dto.setTitle(coupon.getTitle());
        dto.setDescription(coupon.getDescription());
        dto.setServiceOption(coupon.getServiceOption());
        dto.setMinimumOrderPrice(coupon.getMinimumOrderPrice());
        dto.setMaxDiscountAmount(coupon.getMaxDiscountAmount());
        dto.setCreatedAt(coupon.getCreatedAt());
        dto.setUpdatedAt(coupon.getUpdatedAt());
        dto.setOneTimePerUser(coupon.isOneTimePerUser());
        dto.setActivationDate(coupon.getActivationDate());
        dto.setCouponType(coupon.effectiveType());
        dto.setApplicableStage(coupon.effectiveStage());
        dto.setOwnerCustomerId(coupon.ownerCustomerId());
        dto.setRewardType(coupon.getRewardType());
        dto.setRewardValue(coupon.getRewardValue());
        dto.setEligibleCustomersCount(coupon.eligibleCustomerIds().size());

        return dto;
    }

    // =========================
    // Get All For Admin
    // =========================

    public List<CouponListDto> getAllForAdmin() {

        return couponRepository.findAll()
                .stream()
                .map(this::toCouponListDto)
                .toList();
    }

    // =========================
    // Search For Admin
    // =========================

    public List<CouponListDto> searchForAdmin(String search) {

        if (search == null || search.isBlank()) {
            return getAllForAdmin();
        }

        return couponRepository.searchCoupons(search.trim())
                .stream()
                .map(this::toCouponListDto)
                .toList();
    }

    // =========================
    // Usages Report (KAN-137)
    // =========================

    public Page<CouponUsageReportDto> getUsagesForAdmin(Integer couponId, int page, int size) {
        if (!couponRepository.existsById(couponId)) {
            throw new ApiException("الكوبون غير موجود", 404);
        }
        return couponUsageRepository
                .findByCouponIdOrderByUsedAtDescIdDesc(couponId, CouponBalanceService.pageRequest(page, size))
                .map(CouponService::toUsageDto);
    }

    static CouponUsageReportDto toUsageDto(CouponUsage usage) {
        Customer customer = usage.getCustomer();
        CarServiceRequest request = usage.getRequest();
        return new CouponUsageReportDto(
                usage.getId(),
                usage.getCoupon() == null ? null : usage.getCoupon().getCode(),
                customer == null ? null : customer.getId(),
                customer == null || customer.getUser() == null ? null : customer.getUser().getFullName(),
                request == null ? null : request.getId(),
                request == null ? null : request.getOrderNumber(),
                usage.getPaymentStage(),
                usage.getDiscountAmount(),
                usage.getPaidAmount(),
                usage.getPaymentRef(),
                usage.getUsedAt()
        );
    }

    /** الكوبونات التي يملكها العميل الحالي (تسويق / أصدقاء وعائلة). */
    public List<OwnedCouponDto> getOwnedCoupons(Customer customer) {
        if (customer == null || customer.getId() == null) {
            throw new ApiException("هذه العملية للعملاء فقط", 403);
        }
        return couponRepository.findByOwnerIdOrderByIdDesc(customer.getId()).stream()
                .map(coupon -> {
                    long earned = balanceTransactionRepository.totalEarnedByCoupon(coupon.getId());
                    return new OwnedCouponDto(
                            coupon.getId(),
                            coupon.getCode(),
                            coupon.getTitle(),
                            coupon.effectiveType(),
                            coupon.getRewardType(),
                            coupon.getRewardValue(),
                            coupon.isActive(),
                            coupon.getExpiryDate(),
                            couponUsageRepository.countByCouponId(coupon.getId()),
                            earned,
                            earned / 100.0,
                            coupon.effectiveType().withdrawable()
                    );
                })
                .toList();
    }

    // =========================
    // Delete Coupon
    // =========================

    @Transactional
    public void deleteCoupon(Integer id) {

        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() ->
                        new ApiException("الكوبون غير موجود", 404)
                );

        long usageCount =
                couponUsageRepository.countByCouponId(id);

        if (usageCount > 0) {
            throw new ApiException(
                    "لا يمكن حذف الكوبون لأنه مستخدم سابقًا، يمكنك تعطيله بدلًا من ذلك"
            );
        }

        couponRepository.delete(coupon);
    }

    // =========================
    // Scheduled Activation (KAN-109)
    // =========================

    /**
     * يفعّل فقط الكوبونات المجدولة (autoActivationPending) عند وصول تاريخ التفعيل.
     * سابقًا كان يعيد تفعيل أي كوبون معطّل يدويًا تاريخ تفعيله في الماضي خلال ثانية.
     */
    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void activateScheduledCoupons() {

        LocalDateTime now = TimeUtil.now();

        List<Coupon> coupons =
                couponRepository
                        .findAllByAutoActivationPendingTrueAndActivationDateLessThanEqual(now);

        if (coupons.isEmpty()) {
            return;
        }

        for (Coupon coupon : coupons) {
            coupon.setActive(true);
            coupon.setAutoActivationPending(false);
        }

        couponRepository.saveAll(coupons);
        coupons.forEach(this::notifyEligibleCustomers);
    }

    // =========================
    // Notifications (Figma 07)
    // =========================

    /** «كوبون جديد» للعملاء الخاصين المستهدفين فقط (لا إشعار تسويقي عام بدون موافقة). */
    void notifyEligibleCustomers(Coupon coupon) {
        if (notificationService == null || coupon == null || coupon.getId() == null
                || coupon.getEligibleCustomers() == null || coupon.getEligibleCustomers().isEmpty()) {
            return;
        }
        for (Customer customer : coupon.getEligibleCustomers()) {
            if (customer.getUser() == null) {
                continue;
            }
            Map<String, String> params = discountParams(coupon);
            params.put("couponCode", coupon.getCode());
            params.put("date", coupon.getExpiryDate() == null ? "" : coupon.getExpiryDate().toString());
            notificationService.sendTemplate(customer.getUser(), NotificationTemplate.COUPON_NEW, params,
                    NotificationEntityType.COUPON, coupon.getId().toString(),
                    "COUPON_NEW:" + coupon.getId());
        }
    }

    private void notifyCouponApplied(CouponUsage usage) {
        if (notificationService == null || usage.getCustomer() == null || usage.getCustomer().getUser() == null
                || usage.getDiscountAmount() == null || usage.getDiscountAmount() <= 0) {
            return;
        }
        Map<String, String> params = new HashMap<>();
        String amount = NotificationService.money(usage.getDiscountAmount());
        params.put("discount", amount + " ر.س");
        params.put("discountEn", "SAR " + amount);
        notificationService.sendTemplate(usage.getCustomer().getUser(), NotificationTemplate.COUPON_APPLIED, params,
                NotificationEntityType.REQUEST,
                usage.getRequest() == null || usage.getRequest().getId() == null
                        ? null : usage.getRequest().getId().toString(),
                usage.getPaymentRef() == null ? null : "COUPON_APPLIED:" + usage.getPaymentRef());
    }

    /**
     * «لا يطير عليك الخصم!»: مرة واحدة لكل عميل خاص لم يستخدم الكوبون، في آخر يوم قبل الانتهاء.
     * كل ساعة؛ المفتاح يمنع التكرار.
     */
    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Riyadh")
    @Transactional
    public void notifyExpiringCoupons() {
        if (notificationService == null) {
            return;
        }
        LocalDate today = LocalDate.now(RIYADH);
        LocalDateTime endOfDay = today.plusDays(1).atStartOfDay();
        long hours = Math.max(1, Duration.between(LocalDateTime.now(RIYADH), endOfDay).toHours());
        for (Coupon coupon : couponRepository.findAllByActiveTrueAndExpiryDate(today)) {
            if (coupon.getEligibleCustomers() == null) {
                continue;
            }
            for (Customer customer : coupon.getEligibleCustomers()) {
                if (customer.getUser() == null
                        || couponUsageRepository.existsByCouponIdAndCustomerId(coupon.getId(), customer.getId())) {
                    continue;
                }
                Map<String, String> params = new HashMap<>();
                params.put("couponCode", coupon.getCode());
                params.put("hours", String.valueOf(hours));
                notificationService.sendTemplate(customer.getUser(), NotificationTemplate.COUPON_EXPIRING, params,
                        NotificationEntityType.COUPON, coupon.getId().toString(),
                        "COUPON_EXPIRING:" + coupon.getId());
            }
        }
    }

    static Map<String, String> discountParams(Coupon coupon) {
        Map<String, String> params = new HashMap<>();
        if (coupon.getDiscountPercentage() != null) {
            params.put("discount", coupon.getDiscountPercentage() + "%");
        } else if (coupon.getFixedDiscount() != null) {
            params.put("discount", coupon.getFixedDiscount() + " ر.س");
            params.put("discountEn", "SAR " + coupon.getFixedDiscount());
        }
        return params;
    }
}
