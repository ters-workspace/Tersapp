package org.example.tears.Service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.ConfirmMobilePaymentRequest;
import org.example.tears.DTO.MobilePaymentResponse;
import org.example.tears.DTO.WalletResponseDto;
import org.example.tears.DTO.WalletTopupRequest;
import org.example.tears.Enums.PaymentMethod;
import org.example.tears.Enums.PaymentStatus;
import org.example.tears.Enums.TransactionType;
import org.example.tears.Model.PaymentIntent;
import org.example.tears.Model.User;
import org.example.tears.Model.Wallet;
import org.example.tears.Model.WalletTransaction;
import org.example.tears.Repository.PaymentIntentRepository;
import org.example.tears.Repository.WalletRepository;
import org.example.tears.Repository.WalletTransactionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import lombok.extern.slf4j.Slf4j;


import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final AuthService authService;
    private final PaymentIntentRepository paymentIntentRepository;


    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${moyasar.secret-key}")
    private String secretKey;



    public Wallet getOrCreate(User user) {
        return walletRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    Wallet w = new Wallet();
                    w.setUser(user);
                    w.setBalance(0);
                    w.setCreatedAt(LocalDateTime.now());
                    return walletRepository.save(w);
                });
    }

    public Wallet getMyWallet(User user) {
        return getOrCreate(user);
    }


    public List<WalletTransaction> getMyTransactions(User user) {
        Wallet wallet = getOrCreate(user);
        return walletTransactionRepository.findByWalletIdOrderByCreatedAtDesc(wallet.getId());
    }

    @Transactional
    public void payFromWallet(User user, Integer amountHalalah, String ref) {

        if (amountHalalah == null || amountHalalah <= 0) {
            throw new ApiException("المبلغ غير صحيح");
        }

        Wallet wallet = walletRepository.findByUserIdForUpdate(user.getId())
                .orElseThrow(() ->
                        new ApiException("المحفظة غير موجودة"));

        if (wallet.getBalance() == null) {
            throw new ApiException("رصيد المحفظة غير موجود");
        }

        // نفس المرجع سبق خصمه (طلب مكرر بنفس مفتاح التكرار): لا خصم ثانٍ. الفحص بعد قفل المحفظة
        // فالطلب المتزامن الثاني ينتظر الأول ثم يرى حركته.
        if (ref != null && walletTransactionRepository.existsByReferenceNumberAndType(ref, TransactionType.PAYMENT)) {
            throw new ApiException("يوجد طلب دفع بنفس المرجع قيد التنفيذ أو مكتمل", 409);
        }

        if (wallet.getBalance() < amountHalalah) {
            throw new ApiException("رصيد المحفظة غير كافي");
        }

        wallet.setBalance(wallet.getBalance() - amountHalalah);
        walletRepository.save(wallet);

        WalletTransaction tx = new WalletTransaction();
        tx.setWallet(wallet);
        tx.setAmount(amountHalalah);
        tx.setType(TransactionType.PAYMENT);
        tx.setPaymentMethod(PaymentMethod.WALLET);
        tx.setReferenceNumber(ref);
        tx.setDescription("Payment for request");
        tx.setCreatedAt(LocalDateTime.now());

        walletTransactionRepository.save(tx);
    }

    /** إيداع رصيد كوبون محوَّل للمحفظة (KAN-134) بمرجع ثابت، مع قفل المحفظة. */
    @Transactional
    public void depositCouponBalance(User user, Integer amountHalalah, String reference, String description) {
        if (amountHalalah == null || amountHalalah <= 0) {
            throw new ApiException("المبلغ غير صحيح");
        }
        getOrCreate(user);
        Wallet wallet = walletRepository.findByUserIdForUpdate(user.getId())
                .orElseThrow(() -> new ApiException("المحفظة غير موجودة"));
        wallet.setBalance((wallet.getBalance() == null ? 0 : wallet.getBalance()) + amountHalalah);
        walletRepository.save(wallet);

        WalletTransaction tx = new WalletTransaction();
        tx.setWallet(wallet);
        tx.setAmount(amountHalalah);
        tx.setType(TransactionType.DEPOSIT);
        tx.setPaymentMethod(PaymentMethod.WALLET);
        tx.setReferenceNumber(reference);
        tx.setDescription(description);
        tx.setCreatedAt(LocalDateTime.now());
        walletTransactionRepository.save(tx);
    }

    @Transactional
    public void deposit(User user, Integer amount) {
        deposit(user, amount, UUID.randomUUID().toString());
    }

    /** إيداع مع قفل المحفظة (لا يضيع إيداع متزامن) ومرجع ثابت يمنع الإيداع المكرر لنفس العملية. */
    @Transactional
    public void deposit(User user, Integer amount, String reference) {
        if (amount == null || amount <= 0) {
            throw new ApiException("المبلغ غير صحيح");
        }
        getOrCreate(user);
        Wallet wallet = walletRepository.findByUserIdForUpdate(user.getId())
                .orElseThrow(() -> new ApiException("المحفظة غير موجودة"));
        if (reference != null && walletTransactionRepository.existsByReferenceNumberAndType(reference, TransactionType.DEPOSIT)) {
            return;
        }

        wallet.setBalance((wallet.getBalance() == null ? 0 : wallet.getBalance()) + amount);
        walletRepository.save(wallet);

        WalletTransaction tx = new WalletTransaction();
        tx.setWallet(wallet);
        tx.setAmount(amount);
        tx.setType(TransactionType.DEPOSIT);
        tx.setPaymentMethod(PaymentMethod.WALLET);
        tx.setReferenceNumber(reference);
        tx.setDescription("Wallet deposit");
        tx.setCreatedAt(LocalDateTime.now());

        walletTransactionRepository.save(tx);
    }

    /** رصيد المحفظة الحالي بالهللة (للملخص الموحد في استجابات الدفع). */
    public Integer balanceHalalah(User user) {
        if (user == null || user.getId() == null) {
            return null;
        }
        return walletRepository.findByUserId(user.getId()).map(Wallet::getBalance).orElse(0);
    }

    /**
     * عملية شحن محفظة؟ النوع WALLET_TOPUP، أو سجلات قديمة أُنشئت قبل ضبط النوع
     * (طريقة الدفع WALLET بدون طلب ولا تقرير).
     */
    public static boolean isTopup(PaymentIntent intent) {
        if (intent == null) {
            return false;
        }
        if (intent.getType() == org.example.tears.Enums.PaymentIntentType.WALLET_TOPUP) {
            return true;
        }
        return intent.getType() == null && intent.getPaymentMethod() == PaymentMethod.WALLET
                && intent.getServiceRequest() == null && intent.getReport() == null;
    }

    /**
     * إكمال شحن موثّق من Moyasar (من التأكيد أو webhook): العملية مقفلة، والإيداع مرة واحدة
     * بمرجع TOPUP:{intentId} حتى لو وصل التأكيد وwebhook معًا.
     */
    @Transactional
    public void completeTopup(PaymentIntent lockedIntent, String paymentId, Integer amountHalalah) {
        if (lockedIntent.getPaymentStatus() == PaymentStatus.PAID) {
            return;
        }
        if (lockedIntent.getCustomer() == null || lockedIntent.getCustomer().getUser() == null) {
            throw new ApiException("عملية الدفع غير مرتبطة بعميل");
        }
        deposit(lockedIntent.getCustomer().getUser(), amountHalalah, "TOPUP:" + lockedIntent.getId());
        lockedIntent.setPaymentStatus(PaymentStatus.PAID);
        lockedIntent.setPaymentId(paymentId);
        lockedIntent.setPaidAt(LocalDateTime.now());
        paymentIntentRepository.save(lockedIntent);
    }

    //لشحن البطاقه من التطبيق
    @Transactional
    public MobilePaymentResponse prepareWalletTopUp(
            HttpServletRequest request,
            WalletTopupRequest dto
    ) {

        User user = authService.getAuthenticatedUser(request);

        if (dto.getAmount() == null || dto.getAmount() <= 0) {
            throw new ApiException("Invalid amount");
        }
        if (user.getCustomer() == null) {
            throw new ApiException("العميل غير موجود");
        }

        PaymentIntent intent = new PaymentIntent();

        intent.setCustomer(user.getCustomer());

        // نوع صريح: يميّز الشحن في التأكيد وwebhook عن دفع الطلبات
        intent.setType(org.example.tears.Enums.PaymentIntentType.WALLET_TOPUP);

        intent.setInitialPaymentAmountHalalah(dto.getAmount());

        intent.setInitialPaymentAmount(dto.getAmount() / 100.0);

        intent.setPaymentMethod(PaymentMethod.WALLET);

        intent.setPaymentStatus(PaymentStatus.INITIATED);

        intent.setCreatedAt(LocalDateTime.now());

        intent.setExpiresAt(org.example.tears.Model.TimeUtil.now().plusMinutes(PaymentIntentService.ATTEMPT_VALIDITY_MINUTES));

        String givenId = UUID.randomUUID().toString();

        intent.setGivenId(givenId);

        paymentIntentRepository.save(intent);

        log.info(
                "Wallet Topup Prepared {}, givenId={}",
                intent.getId(),
                givenId
        );

        return new MobilePaymentResponse(

                intent.getId(),

                intent.getId(),

                givenId,

                dto.getAmount(),

                "SAR",

                "Wallet Topup",

                "PREPARED"

        );
    }

    //للرد على الشحن من التطبيق
    @Transactional
    public WalletResponseDto confirmWalletTopup(
            ConfirmMobilePaymentRequest dto,
            HttpServletRequest request
    ) {

        User user = authService.getAuthenticatedUser(request);

        if (dto == null || dto.getPaymentAttemptId() == null || dto.getPaymentId() == null
                || dto.getPaymentId().isBlank()) {
            throw new ApiException("رقم عملية الدفع غير موجود");
        }

        // قفل العملية: تأكيدان متزامنان (أو تأكيد وwebhook) لا يودعان مرتين
        PaymentIntent intent =
                paymentIntentRepository.findByIdForUpdate(dto.getPaymentAttemptId())
                        .orElseThrow(() ->
                                new ApiException("Payment attempt not found"));

        if (!isTopup(intent)) {
            throw new ApiException("عملية شحن المحفظة غير موجودة");
        }
        if (intent.getCustomer() == null || user.getCustomer() == null
                || !intent.getCustomer().getId().equals(user.getCustomer().getId())) {
            throw new ApiException("عملية الدفع لا تخص هذا العميل", 403);
        }

        if (intent.getPaymentStatus() == PaymentStatus.PAID) {
            // مكتملة سابقًا: نفس النتيجة دون إيداع جديد (مع رفض رقم دفع مختلف)
            if (intent.getPaymentId() != null && !intent.getPaymentId().equals(dto.getPaymentId())) {
                throw new ApiException("يوجد طلب دفع بنفس المرجع قيد التنفيذ أو مكتمل", 409);
            }
            Wallet wallet = getMyWallet(user);
            return new WalletResponseDto(wallet.getId(), wallet.getBalance(), wallet.getBalance() / 100.0);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");

        ResponseEntity<Map> response =
                restTemplate.exchange(
                        "https://api.moyasar.com/v1/payments/" + dto.getPaymentId(),
                        HttpMethod.GET,
                        new HttpEntity<>(headers),
                        Map.class
                );

        Map<String, Object> payment = response.getBody();

        if (payment == null) {
            throw new ApiException("Payment not found");
        }

        if (!"paid".equalsIgnoreCase(String.valueOf(payment.get("status")))) {
            throw new ApiException("Payment not completed");
        }

        if (!(payment.get("amount") instanceof Number paidAmount)) {
            throw new ApiException("Amount mismatch");
        }
        Integer amount = paidAmount.intValue();

        if (!amount.equals(intent.getInitialPaymentAmountHalalah())) {
            throw new ApiException("Amount mismatch");
        }

        if (!"SAR".equals(String.valueOf(payment.get("currency")))) {
            throw new ApiException("Currency mismatch");
        }

        Object metaObj = payment.get("metadata");

        if (!(metaObj instanceof Map<?, ?> metadata)) {
            throw new ApiException("Metadata missing");
        }

        Object givenId = metadata.get("givenId");

        if (givenId == null || !givenId.toString().equals(intent.getGivenId())) {
            throw new ApiException("GivenId mismatch");
        }

        // الإيداع مرة واحدة بمرجع العملية حتى مع وصول webhook لنفس الدفع
        completeTopup(intent, dto.getPaymentId(), amount);

        Wallet wallet = getMyWallet(user);

        return new WalletResponseDto(
                wallet.getId(),
                wallet.getBalance(),
                wallet.getBalance() / 100.0
        );
    }

    @Transactional
    public void refundToWallet(
            User user,
            Integer amountHalalah,
            String referenceNumber,
            String description
    ) {

        if (amountHalalah == null || amountHalalah <= 0) {
            throw new ApiException("مبلغ الاسترداد غير صحيح");
        }

        Wallet wallet =
                walletRepository.findByUserIdForUpdate(user.getId())
                        .orElseGet(() -> {

                            Wallet newWallet = new Wallet();

                            newWallet.setUser(user);
                            newWallet.setBalance(0);
                            newWallet.setCreatedAt(LocalDateTime.now());

                            return walletRepository.save(newWallet);
                        });

        wallet.setBalance(
                wallet.getBalance() + amountHalalah
        );

        walletRepository.save(wallet);

        WalletTransaction transaction =
                new WalletTransaction();

        transaction.setWallet(wallet);
        transaction.setAmount(amountHalalah);
        transaction.setType(TransactionType.REFUND);
        transaction.setPaymentMethod(PaymentMethod.WALLET);
        transaction.setReferenceNumber(referenceNumber);
        transaction.setDescription(description);
        transaction.setCreatedAt(LocalDateTime.now());

        walletTransactionRepository.save(transaction);
    }

}