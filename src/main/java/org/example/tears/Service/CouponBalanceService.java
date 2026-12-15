package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.CouponBalanceDto;
import org.example.tears.DTO.CouponBalanceTransactionDto;
import org.example.tears.DTO.CouponWithdrawalDto;
import org.example.tears.Enums.CouponBalanceTxType;
import org.example.tears.Enums.CouponRewardType;
import org.example.tears.Enums.CouponType;
import org.example.tears.Enums.CouponWithdrawalStatus;
import org.example.tears.InpDTO.CouponBalanceTransferRequest;
import org.example.tears.InpDTO.CouponWithdrawalCreateRequest;
import org.example.tears.InpDTO.CouponWithdrawalDecisionRequest;
import org.example.tears.Model.*;
import org.example.tears.Repository.CouponBalanceTransactionRepository;
import org.example.tears.Repository.CouponWithdrawalRequestRepository;
import org.example.tears.Repository.CustomerRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * رصيد الكوبونات (KAN-134 / KAN-135 / KAN-138).
 * - عمولة صاحب كوبون التسويق / الأصدقاء والعائلة عند كل استخدام ناجح (مرة واحدة لكل استخدام).
 * - التسويق: تحويل للمحفظة أو طلب سحب. الأصدقاء والعائلة: تحويل للمحفظة فقط.
 * - كل حركة لها reference فريد، والعمليات على رصيد العميل تقفل صف العميل.
 */
@Service
@RequiredArgsConstructor
public class CouponBalanceService {

    static final String WITHDRAW_FF_NOT_ALLOWED =
            "رصيد كوبون الأصدقاء والعائلة للاستخدام داخل التطبيق فقط ولا يمكن سحبه";

    private final CouponBalanceTransactionRepository txRepo;
    private final CouponWithdrawalRequestRepository withdrawalRepo;
    private final CustomerRepository customerRepository;
    private final WalletService walletService;

    // =========================
    // العمولة
    // =========================

    /** عمولة الاستخدام بالهللة حسب إعداد الكوبون. */
    public static int rewardHalalah(Coupon coupon, Double paidAmountSar) {
        if (coupon == null || coupon.getRewardType() == null || coupon.getRewardValue() == null
                || coupon.getRewardValue() <= 0) {
            return 0;
        }
        double sar = coupon.getRewardType() == CouponRewardType.FIXED
                ? coupon.getRewardValue()
                : Math.max(0, paidAmountSar == null ? 0 : paidAmountSar) * coupon.getRewardValue() / 100.0;
        return (int) Math.round(sar * 100);
    }

    /**
     * يسجل عمولة صاحب الكوبون لاستخدام ناجح. لا شيء إذا: النوع لا يكسب رصيدًا، أو لا يوجد صاحب،
     * أو المستخدم هو صاحب الكوبون، أو العمولة صفر، أو سبق تسجيلها لنفس الاستخدام.
     */
    @Transactional
    public CouponBalanceTransaction earnForUsage(CouponUsage usage) {
        if (usage == null || usage.getId() == null || usage.getCoupon() == null) {
            return null;
        }
        Coupon coupon = usage.getCoupon();
        CouponType kind = coupon.effectiveType();
        Customer owner = coupon.getOwner();
        if (!kind.earnsBalance() || owner == null || owner.getId() == null) {
            return null;
        }
        if (usage.getCustomer() != null && owner.getId().equals(usage.getCustomer().getId())) {
            return null;
        }
        int amount = rewardHalalah(coupon, usage.getPaidAmount());
        String reference = "EARN:USAGE:" + usage.getId();
        if (amount <= 0 || txRepo.existsByReference(reference)) {
            return null;
        }
        CouponBalanceTransaction tx = newTx(owner, kind, CouponBalanceTxType.EARNED, amount, reference);
        tx.setCoupon(coupon);
        tx.setUsage(usage);
        tx.setNote("عمولة استخدام الكوبون " + coupon.getCode()
                + (usage.getRequest() != null && usage.getRequest().getOrderNumber() != null
                ? " للطلب #" + usage.getRequest().getOrderNumber() : ""));
        return txRepo.save(tx);
    }

    // =========================
    // العميل
    // =========================

    public CouponBalanceDto getBalance(Customer customer) {
        requireCustomer(customer);
        long marketing = txRepo.balance(customer.getId(), CouponType.MARKETING);
        long friends = txRepo.balance(customer.getId(), CouponType.FRIENDS_FAMILY);
        return new CouponBalanceDto(marketing, sar(marketing), friends, sar(friends), marketing, sar(marketing));
    }

    public Page<CouponBalanceTransactionDto> getTransactions(Customer customer, int page, int size) {
        requireCustomer(customer);
        return txRepo.findByCustomerIdOrderByCreatedAtDescIdDesc(customer.getId(), pageRequest(page, size))
                .map(CouponBalanceService::toDto);
    }

    /** استخدام الرصيد داخل التطبيق: تحويله للمحفظة (مسموح للنوعين). */
    @Transactional
    public CouponBalanceDto transferToWallet(User user, CouponBalanceTransferRequest dto) {
        Customer customer = lockCustomer(user);
        CouponType kind = balanceKind(dto.getBalanceKind());
        int amount = positive(dto.getAmount());
        ensureEnough(customer, kind, amount);

        String reference = "TRANSFER:" + UUID.randomUUID();
        CouponBalanceTransaction tx = newTx(customer, kind, CouponBalanceTxType.TRANSFERRED_TO_WALLET, amount, reference);
        tx.setNote("تحويل رصيد الكوبون إلى المحفظة");
        txRepo.save(tx);
        walletService.depositCouponBalance(user, amount, "COUPON-" + reference,
                kind == CouponType.MARKETING ? "تحويل رصيد كوبون التسويق" : "تحويل رصيد كوبون الأصدقاء والعائلة");
        return getBalance(customer);
    }

    /** طلب سحب: لرصيد التسويق فقط؛ المبلغ يُحجز فورًا ويعود إذا رُفض الطلب. */
    @Transactional
    public CouponWithdrawalDto requestWithdrawal(User user, CouponWithdrawalCreateRequest dto) {
        if (dto.getBalanceKind() != null && !dto.getBalanceKind().withdrawable()) {
            // KAN-135: رصيد الأصدقاء والعائلة لا يُسحب
            throw new ApiException(WITHDRAW_FF_NOT_ALLOWED);
        }
        Customer customer = lockCustomer(user);
        int amount = positive(dto.getAmount());
        ensureEnough(customer, CouponType.MARKETING, amount);

        CouponWithdrawalRequest withdrawal = new CouponWithdrawalRequest();
        withdrawal.setCustomer(customer);
        withdrawal.setAmountHalalah(amount);
        withdrawal.setStatus(CouponWithdrawalStatus.PENDING);
        withdrawal.setIban(dto.getIban() == null ? null : dto.getIban().trim().toUpperCase());
        withdrawal.setCustomerNote(dto.getNote());
        withdrawal.setCreatedAt(TimeUtil.now());
        withdrawal = withdrawalRepo.save(withdrawal);

        CouponBalanceTransaction hold = newTx(customer, CouponType.MARKETING,
                CouponBalanceTxType.WITHDRAWAL_REQUESTED, amount, "WITHDRAW:" + withdrawal.getId());
        hold.setWithdrawal(withdrawal);
        hold.setNote("طلب سحب رصيد كوبون التسويق");
        txRepo.save(hold);
        return toDto(withdrawal, false);
    }


    public Page<CouponWithdrawalDto> myWithdrawals(Customer customer, int page, int size) {
        requireCustomer(customer);
        return withdrawalRepo.findByCustomerIdOrderByCreatedAtDescIdDesc(customer.getId(), pageRequest(page, size))
                .map(w -> toDto(w, false));
    }

    // =========================
    // الإدارة
    // =========================

    public Page<CouponWithdrawalDto> adminWithdrawals(CouponWithdrawalStatus status, int page, int size) {
        PageRequest pageable = pageRequest(page, size);
        Page<CouponWithdrawalRequest> result = status == null
                ? withdrawalRepo.findAllByOrderByCreatedAtDescIdDesc(pageable)
                : withdrawalRepo.findByStatusOrderByCreatedAtAscIdAsc(status, pageable);
        return result.map(w -> toDto(w, true));
    }

    public Page<CouponBalanceTransactionDto> adminCustomerTransactions(Integer customerId, int page, int size) {
        if (customerId == null || !customerRepository.existsById(customerId)) {
            throw new ApiException("العميل غير موجود", 404);
        }
        return txRepo.findByCustomerIdOrderByCreatedAtDescIdDesc(customerId, pageRequest(page, size))
                .map(CouponBalanceService::toDto);
    }

    public CouponBalanceDto adminCustomerBalance(Integer customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ApiException("العميل غير موجود", 404));
        return getBalance(customer);
    }

    /** تم التحويل البنكي فعليًا: يُغلق الطلب (المبلغ محجوز مسبقًا فلا حركة جديدة). */
    @Transactional
    public CouponWithdrawalDto markPaid(Integer withdrawalId, CouponWithdrawalDecisionRequest dto, User admin) {
        CouponWithdrawalRequest withdrawal = pendingWithdrawal(withdrawalId);
        if (dto == null || dto.getPayoutReference() == null || dto.getPayoutReference().isBlank()) {
            throw new ApiException("مرجع التحويل مطلوب");
        }
        withdrawal.setStatus(CouponWithdrawalStatus.PAID);
        withdrawal.setPayoutReference(dto.getPayoutReference().trim());
        withdrawal.setAdminNote(dto.getNote());
        withdrawal.setProcessedByUserId(admin == null ? null : admin.getId());
        withdrawal.setProcessedAt(TimeUtil.now());
        return toDto(withdrawalRepo.save(withdrawal), true);
    }

    /** رفض السحب: يعود المبلغ المحجوز لرصيد التسويق مرة واحدة. */
    @Transactional
    public CouponWithdrawalDto reject(Integer withdrawalId, CouponWithdrawalDecisionRequest dto, User admin) {
        CouponWithdrawalRequest withdrawal = pendingWithdrawal(withdrawalId);
        if (dto == null || dto.getNote() == null || dto.getNote().isBlank()) {
            throw new ApiException("سبب الرفض مطلوب");
        }
        withdrawal.setStatus(CouponWithdrawalStatus.REJECTED);
        withdrawal.setAdminNote(dto.getNote().trim());
        withdrawal.setProcessedByUserId(admin == null ? null : admin.getId());
        withdrawal.setProcessedAt(TimeUtil.now());
        withdrawalRepo.save(withdrawal);

        String reference = "WITHDRAW-RETURN:" + withdrawal.getId();
        if (!txRepo.existsByReference(reference)) {
            CouponBalanceTransaction back = newTx(withdrawal.getCustomer(), CouponType.MARKETING,
                    CouponBalanceTxType.WITHDRAWAL_RETURNED, withdrawal.getAmountHalalah(), reference);
            back.setWithdrawal(withdrawal);
            back.setNote("إرجاع مبلغ طلب سحب مرفوض");
            txRepo.save(back);
        }
        return toDto(withdrawal, true);
    }

    // =========================
    // Helpers
    // =========================

    private CouponWithdrawalRequest pendingWithdrawal(Integer withdrawalId) {
        CouponWithdrawalRequest withdrawal = withdrawalRepo.findByIdForUpdate(withdrawalId)
                .orElseThrow(() -> new ApiException("طلب السحب غير موجود", 404));
        if (withdrawal.getStatus() != CouponWithdrawalStatus.PENDING) {
            throw new ApiException("تمت معالجة طلب السحب مسبقًا", 409);
        }
        return withdrawal;
    }

    private Customer lockCustomer(User user) {
        if (user == null || user.getCustomer() == null || user.getCustomer().getId() == null) {
            throw new ApiException("هذه العملية للعملاء فقط", 403);
        }
        return customerRepository.findByIdForUpdate(user.getCustomer().getId())
                .orElseThrow(() -> new ApiException("العميل غير موجود", 404));
    }

    private void ensureEnough(Customer customer, CouponType kind, int amount) {
        long balance = txRepo.balance(customer.getId(), kind);
        if (balance < amount) {
            throw new ApiException("رصيد الكوبون غير كافٍ");
        }
    }

    private static CouponType balanceKind(CouponType kind) {
        if (kind == null || !kind.earnsBalance()) {
            throw new ApiException("نوع الرصيد يجب أن يكون MARKETING أو FRIENDS_FAMILY");
        }
        return kind;
    }

    private static int positive(Integer amount) {
        if (amount == null || amount <= 0) {
            throw new ApiException("المبلغ يجب أن يكون أكبر من صفر");
        }
        return amount;
    }

    private static void requireCustomer(Customer customer) {
        if (customer == null || customer.getId() == null) {
            throw new ApiException("هذه العملية للعملاء فقط", 403);
        }
    }

    static PageRequest pageRequest(int page, int size) {
        if (page < 0) {
            throw new ApiException("رقم الصفحة غير صحيح");
        }
        if (size < 1 || size > 100) {
            throw new ApiException("حجم الصفحة يجب أن يكون بين 1 و100");
        }
        return PageRequest.of(page, size);
    }

    private static CouponBalanceTransaction newTx(Customer customer, CouponType kind, CouponBalanceTxType type,
                                                  int amount, String reference) {
        CouponBalanceTransaction tx = new CouponBalanceTransaction();
        tx.setCustomer(customer);
        tx.setBalanceKind(kind);
        tx.setType(type);
        tx.setAmountHalalah(amount);
        tx.setReference(reference);
        tx.setCreatedAt(TimeUtil.now());
        return tx;
    }

    static double sar(long halalah) {
        return halalah / 100.0;
    }

    static CouponBalanceTransactionDto toDto(CouponBalanceTransaction tx) {
        return new CouponBalanceTransactionDto(
                tx.getId(),
                tx.getType(),
                tx.getBalanceKind(),
                tx.signedAmount(),
                sar(tx.signedAmount()),
                tx.getCoupon() == null ? null : tx.getCoupon().getCode(),
                tx.getUsage() == null || tx.getUsage().getRequest() == null
                        ? null : tx.getUsage().getRequest().getOrderNumber(),
                tx.getWithdrawal() == null ? null : tx.getWithdrawal().getId(),
                tx.getReference(),
                tx.getNote(),
                tx.getCreatedAt()
        );
    }

    static CouponWithdrawalDto toDto(CouponWithdrawalRequest w, boolean forAdmin) {
        String iban = w.getIban();
        String last4 = iban == null || iban.length() < 4 ? null : iban.substring(iban.length() - 4);
        String name = forAdmin && w.getCustomer() != null && w.getCustomer().getUser() != null
                ? w.getCustomer().getUser().getFullName() : null;
        return new CouponWithdrawalDto(
                w.getId(),
                w.getCustomer() == null ? null : w.getCustomer().getId(),
                name,
                w.getAmountHalalah() == null ? 0 : w.getAmountHalalah(),
                sar(w.getAmountHalalah() == null ? 0 : w.getAmountHalalah()),
                w.getStatus(),
                forAdmin ? iban : null,
                last4,
                w.getCustomerNote(),
                w.getAdminNote(),
                w.getPayoutReference(),
                w.getCreatedAt(),
                w.getProcessedAt()
        );
    }
}
