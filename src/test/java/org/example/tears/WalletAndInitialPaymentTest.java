package org.example.tears;

import jakarta.servlet.http.HttpServletRequest;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.ConfirmMobilePaymentRequest;
import org.example.tears.InpDTO.CreateRequestStepDto;
import org.example.tears.DTO.MobilePaymentResponse;
import org.example.tears.DTO.WalletResponseDto;
import org.example.tears.DTO.WalletTopupRequest;
import org.example.tears.Enums.CouponStage;
import org.example.tears.Enums.PaymentIntentType;
import org.example.tears.Enums.PaymentMethod;
import org.example.tears.Enums.PaymentStatus;
import org.example.tears.Enums.TransactionType;
import org.example.tears.Enums.UserRole;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.OutDTO.RequestResponseDto;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * المحفظة كطريقة دفع حقيقية والدفعة الأولية:
 * لا رصيد سالب، لا خصم مكرر بنفس المرجع، شحن آمن (المالك/النوع/التكرار)، والكوبون الأولي يُحفظ ويُسجل بعد الدفع فقط.
 */
class WalletAndInitialPaymentTest {

    private WalletRepository walletRepo;
    private WalletTransactionRepository txRepo;
    private PaymentIntentRepository intentRepo;
    private AuthService auth;
    private RestTemplate moyasar;
    private WalletService wallets;

    private final Map<Integer, Wallet> walletsByUser = new HashMap<>();
    private final List<WalletTransaction> transactions = new ArrayList<>();
    private final Map<Integer, PaymentIntent> intents = new HashMap<>();

    private User owner;
    private User stranger;
    private HttpServletRequest ownerHttp;
    private HttpServletRequest strangerHttp;

    @BeforeEach
    void setUp() {
        owner = user(1, 11);
        stranger = user(2, 12);
        walletRepo = mock(WalletRepository.class);
        when(walletRepo.findByUserId(anyInt())).thenAnswer(i -> Optional.ofNullable(walletsByUser.get(i.getArgument(0))));
        when(walletRepo.findByUserIdForUpdate(anyInt()))
                .thenAnswer(i -> Optional.ofNullable(walletsByUser.get(i.getArgument(0))));
        when(walletRepo.save(any())).thenAnswer(i -> {
            Wallet w = i.getArgument(0);
            walletsByUser.put(w.getUser().getId(), w);
            return w;
        });
        txRepo = mock(WalletTransactionRepository.class);
        when(txRepo.save(any())).thenAnswer(i -> {
            transactions.add(i.getArgument(0));
            return i.getArgument(0);
        });
        when(txRepo.existsByReferenceNumberAndType(anyString(), any())).thenAnswer(i -> transactions.stream()
                .anyMatch(t -> i.getArgument(0).equals(t.getReferenceNumber()) && t.getType() == i.getArgument(1)));
        intentRepo = mock(PaymentIntentRepository.class);
        when(intentRepo.save(any())).thenAnswer(i -> {
            PaymentIntent p = i.getArgument(0);
            if (p.getId() == null) {
                p.setId(500 + intents.size());
            }
            intents.put(p.getId(), p);
            return p;
        });
        when(intentRepo.findById(anyInt())).thenAnswer(i -> Optional.ofNullable(intents.get(i.getArgument(0))));
        when(intentRepo.findByIdForUpdate(anyInt())).thenAnswer(i -> Optional.ofNullable(intents.get(i.getArgument(0))));
        when(intentRepo.findByInvoiceId(anyString())).thenAnswer(i -> intents.values().stream()
                .filter(p -> i.getArgument(0).equals(p.getInvoiceId())).findFirst());
        when(intentRepo.findByGivenId(anyString())).thenAnswer(i -> intents.values().stream()
                .filter(p -> i.getArgument(0).equals(p.getGivenId())).findFirst());

        auth = mock(AuthService.class);
        ownerHttp = mock(HttpServletRequest.class);
        strangerHttp = mock(HttpServletRequest.class);
        when(auth.getAuthenticatedUser(ownerHttp)).thenReturn(owner);
        when(auth.getAuthenticatedUser(strangerHttp)).thenReturn(stranger);

        wallets = new WalletService(walletRepo, txRepo, auth, intentRepo);
        moyasar = mock(RestTemplate.class);
        ReflectionTestUtils.setField(wallets, "restTemplate", moyasar);
        ReflectionTestUtils.setField(wallets, "secretKey", "sk_test");
    }

    // ================= الخصم من المحفظة =================

    @Test
    void walletNeverGoesNegative() {
        wallet(owner, 1_000);
        assertEquals("رصيد المحفظة غير كافي",
                assertThrows(ApiException.class, () -> wallets.payFromWallet(owner, 1_001, "REF-1")).getMessage());
        assertEquals(1_000, walletsByUser.get(owner.getId()).getBalance());
        assertTrue(transactions.isEmpty());

        wallets.payFromWallet(owner, 1_000, "REF-2");
        assertEquals(0, walletsByUser.get(owner.getId()).getBalance());
        assertEquals(TransactionType.PAYMENT, transactions.get(0).getType());
    }

    @Test
    void sameReferenceIsNeverChargedTwice() {
        wallet(owner, 10_000);
        wallets.payFromWallet(owner, 3_000, "REQ-IDEM:1:abc");
        ApiException duplicate = assertThrows(ApiException.class,
                () -> wallets.payFromWallet(owner, 3_000, "REQ-IDEM:1:abc"));
        assertEquals(409, duplicate.getStatus());
        assertEquals(7_000, walletsByUser.get(owner.getId()).getBalance());
        assertEquals(1, transactions.size());
    }

    @Test
    void depositWithTheSameReferenceIsAppliedOnce() {
        wallet(owner, 0);
        wallets.deposit(owner, 500, "TOPUP:9");
        wallets.deposit(owner, 500, "TOPUP:9");
        assertEquals(500, walletsByUser.get(owner.getId()).getBalance());
        assertThrows(ApiException.class, () -> wallets.deposit(owner, 0, "X"));
        assertThrows(ApiException.class, () -> wallets.deposit(owner, -5, "Y"));
    }

    // ================= شحن المحفظة =================

    @Test
    void topupIsTypedConfirmedOnceAndOnlyByItsOwner() {
        wallet(owner, 0);
        WalletTopupRequest topup = new WalletTopupRequest();
        topup.setAmount(5_000);
        MobilePaymentResponse prepared = wallets.prepareWalletTopUp(ownerHttp, topup);
        PaymentIntent intent = intents.get(prepared.getPaymentAttemptId());
        assertEquals(PaymentIntentType.WALLET_TOPUP, intent.getType());

        moyasarPayment("pay_t", "paid", 5_000, prepared.getGivenId());
        // عميل آخر لا يؤكد شحن غيره
        ApiException foreign = assertThrows(ApiException.class,
                () -> wallets.confirmWalletTopup(confirm(intent.getId(), "pay_t"), strangerHttp));
        assertEquals(403, foreign.getStatus());

        WalletResponseDto first = wallets.confirmWalletTopup(confirm(intent.getId(), "pay_t"), ownerHttp);
        WalletResponseDto again = wallets.confirmWalletTopup(confirm(intent.getId(), "pay_t"), ownerHttp);
        assertEquals(5_000, first.getBalance());
        assertEquals(5_000, again.getBalance(), "التأكيد المكرر لا يودع مرة ثانية");
        assertEquals(PaymentStatus.PAID, intent.getPaymentStatus());
        assertEquals(1, transactions.stream().filter(t -> t.getType() == TransactionType.DEPOSIT).count());
        // رقم دفع مختلف لعملية مكتملة يُرفض
        assertThrows(ApiException.class, () -> wallets.confirmWalletTopup(confirm(intent.getId(), "pay_other"), ownerHttp));
    }

    @Test
    void topupConfirmRejectsUnpaidMismatchedOrNonTopupAttempts() {
        wallet(owner, 0);
        WalletTopupRequest topup = new WalletTopupRequest();
        topup.setAmount(5_000);
        MobilePaymentResponse prepared = wallets.prepareWalletTopUp(ownerHttp, topup);

        moyasarPayment("pay_fail", "failed", 5_000, prepared.getGivenId());
        assertThrows(ApiException.class, () -> wallets.confirmWalletTopup(confirm(prepared.getPaymentAttemptId(), "pay_fail"), ownerHttp));
        moyasarPayment("pay_less", "paid", 100, prepared.getGivenId());
        assertThrows(ApiException.class, () -> wallets.confirmWalletTopup(confirm(prepared.getPaymentAttemptId(), "pay_less"), ownerHttp));
        moyasarPayment("pay_ref", "paid", 5_000, "another-given-id");
        assertThrows(ApiException.class, () -> wallets.confirmWalletTopup(confirm(prepared.getPaymentAttemptId(), "pay_ref"), ownerHttp));

        // عملية دفع طلب (ليست شحنًا) لا تُستخدم لشحن المحفظة
        PaymentIntent requestPayment = new PaymentIntent();
        requestPayment.setType(PaymentIntentType.REQUEST);
        requestPayment.setCustomer(owner.getCustomer());
        requestPayment.setInitialPaymentAmountHalalah(5_000);
        requestPayment.setGivenId("g-req");
        intentRepo.save(requestPayment);
        moyasarPayment("pay_req", "paid", 5_000, "g-req");
        assertThrows(ApiException.class, () -> wallets.confirmWalletTopup(confirm(requestPayment.getId(), "pay_req"), ownerHttp));

        assertEquals(0, walletsByUser.get(owner.getId()).getBalance());
        assertTrue(transactions.isEmpty());
    }

    // ================= الدفعة الأولية =================

    @Test
    void initialPaymentKeepsTheCouponAndRecordsUsageOnlyAfterGatewaySuccess() {
        PaymentIntentService payments = paymentService();
        CouponService coupons = (CouponService) ReflectionTestUtils.getField(payments, "couponService");
        CarServiceRequestService requests = (CarServiceRequestService) ReflectionTestUtils.getField(payments, "carServiceRequestService");

        CarServiceRequest draft = new CarServiceRequest();
        draft.setCustomer(owner.getCustomer());
        draft.setPaymentMethod(PaymentMethod.VISA);
        draft.setEstimatedPrice(90.0);
        draft.setOriginalPrice(100.0);
        draft.setDiscount(10.0);
        draft.setCouponValid(true);
        CreateRequestStepDto dto = new CreateRequestStepDto();
        dto.setCouponCode(" save10 ");
        when(requests.buildValidatedRequest(owner, dto)).thenReturn(draft);

        MobilePaymentResponse prepared = payments.prepareMobilePayment(ownerHttp, dto);

        assertEquals(9_000, prepared.getAmount(), "المبلغ بعد الخصم من الخادم");
        PaymentIntent intent = intents.get(prepared.getPaymentAttemptId());
        assertEquals("SAVE10", intent.getCouponCode(), "الكوبون محفوظ على المحاولة ليُسجل بعد الدفع");
        assertEquals("MOYASAR", prepared.getPayment().getMethod());
        assertEquals(10.0, prepared.getPayment().getDiscountAmount());
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());

        // فشل الدفع: لا استخدام
        ReflectionTestUtils.setField(payments, "restTemplate", moyasar);
        moyasarPayment("pay_i", "failed", 9_000, prepared.getGivenId());
        assertThrows(ApiException.class, () -> payments.confirmMobilePayment(confirm(intent.getId(), "pay_i"), ownerHttp));
        verify(coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void initialWalletPaymentWithIdempotencyKeyIsChargedOnce() {
        wallet(owner, 50_000);
        PaymentIntentService payments = paymentService(wallets);
        CarServiceRequestService requests = (CarServiceRequestService) ReflectionTestUtils.getField(payments, "carServiceRequestService");
        CarServiceRequestRepository requestRepo = (CarServiceRequestRepository) ReflectionTestUtils.getField(payments, "requestRepository");
        when(requestRepo.save(any())).thenAnswer(i -> {
            CarServiceRequest r = i.getArgument(0);
            if (r.getId() == null) {
                r.setId(77);
            }
            return r;
        });
        when(requests.toResponseDto(any())).thenAnswer(i -> new RequestResponseDto());
        when(requests.buildValidatedRequest(eq(owner), any())).thenAnswer(i -> {
            CarServiceRequest draft = new CarServiceRequest();
            draft.setCustomer(owner.getCustomer());
            draft.setEstimatedPrice(120.0);
            draft.setOriginalPrice(120.0);
            draft.setDiscount(0.0);
            return draft;
        });
        when(ownerHttp.getHeader("Idempotency-Key")).thenReturn("tap-1");

        RequestResponseDto first = payments.payRequestWithWallet(ownerHttp, new CreateRequestStepDto());
        ApiException second = assertThrows(ApiException.class,
                () -> payments.payRequestWithWallet(ownerHttp, new CreateRequestStepDto()));

        assertEquals(409, second.getStatus());
        assertEquals(38_000, walletsByUser.get(owner.getId()).getBalance(), "خُصم مرة واحدة فقط");
        assertEquals("WALLET", first.getPayment().getMethod());
        assertEquals("INITIAL", first.getPayment().getStage());
        assertEquals(38_000, first.getPayment().getWalletBalanceHalalah());
        assertEquals("REQ-IDEM:1:tap-1", first.getPayment().getPaymentReference());
    }

    // =====================================================================
    // ================= الدفعة الأولية من الـEndpoint الفعلي =================

    private static final String PAY = "/api/v1/tears/payment";

    /** خدمة دفع كاملة لمسار الدفعة الأولية + MockMvc على المتحكمين الحقيقيين. */
    private final class InitialHarness {
        final PaymentIntentService payments;
        final CouponService coupons;
        final CarServiceRequestRepository requestRepo;
        final Map<Integer, CarServiceRequest> created = new HashMap<>();
        final org.springframework.test.web.servlet.MockMvc mvc;
        // تسعير المسودة كما يحسبه الخادم (قابل للتغيير لكل اختبار)
        double price = 90.0;
        double discount = 10.0;
        boolean couponValid = true;

        InitialHarness(WalletService walletService) {
            payments = paymentService(walletService);
            ReflectionTestUtils.setField(payments, "webhookToken", "hook-token");
            ReflectionTestUtils.setField(payments, "callbackUrl", "https://cb");
            ReflectionTestUtils.setField(payments, "successUrl", "https://ok");
            ReflectionTestUtils.setField(payments, "backUrl", "https://back");
            coupons = (CouponService) ReflectionTestUtils.getField(payments, "couponService");
            requestRepo = (CarServiceRequestRepository) ReflectionTestUtils.getField(payments, "requestRepository");
            when(requestRepo.save(any())).thenAnswer(i -> {
                CarServiceRequest r = i.getArgument(0);
                if (r.getId() == null) {
                    r.setId(900 + created.size());
                }
                created.put(r.getId(), r);
                return r;
            });
            when(requestRepo.findById(anyInt())).thenAnswer(i -> Optional.ofNullable(created.get(i.getArgument(0))));
            CarServiceRequestService requests = (CarServiceRequestService) ReflectionTestUtils.getField(payments, "carServiceRequestService");
            when(requests.toResponseDto(any())).thenAnswer(i -> {
                CarServiceRequest r = i.getArgument(0);
                RequestResponseDto dto = new RequestResponseDto();
                dto.setId(r.getId());
                dto.setOrderNumber(r.getOrderNumber());
                dto.setStatus("REQUEST_CREATED");
                return dto;
            });
            when(requests.buildValidatedRequest(eq(owner), any())).thenAnswer(i -> draft());
            when(auth.getAuthenticatedUser(any(HttpServletRequest.class))).thenAnswer(i ->
                    "other".equals(((HttpServletRequest) i.getArgument(0)).getHeader("X-Test-User")) ? stranger : owner);
            mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders
                    .standaloneSetup(new org.example.tears.Controller.PaymentIntentController(payments),
                            new org.example.tears.Controller.WalletController(walletService, auth, payments))
                    .setControllerAdvice(new org.example.tears.Advise.AdviseController(),
                            new org.example.tears.Advise.ApiMessageResponseAdvice())
                    .defaultRequest(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")
                            .accept(org.springframework.http.MediaType.APPLICATION_JSON))
                    .build();
        }

        /** المسودة بعد الكوبون كما يحسبها الخادم: 100 − 10 = 90 ر.س. */
        CarServiceRequest draft() {
            Car car = new Car();
            car.setId(5);
            car.setPlateNumberArabic("أ ب ج 123");
            car.setPlateNumberEnglish("ABC 123");
            Location location = new Location();
            location.setAddress("الرياض");
            CarServiceRequest d = new CarServiceRequest();
            d.setCustomer(owner.getCustomer());
            d.setCar(car);
            d.setLocation(location);
            d.setServiceOption(org.example.tears.Enums.ServiceOption.FULL_MAINTENANCE);
            d.setAppointmentDate(java.time.LocalDate.of(2026, 12, 20));
            d.setAppointmentTime(java.time.LocalTime.of(10, 0));
            d.setPaymentMethod(PaymentMethod.VISA);
            d.setEstimatedPrice(price);
            d.setOriginalPrice(100.0);
            d.setDiscount(discount);
            d.setCouponValid(couponValid);
            return d;
        }

        com.fasterxml.jackson.databind.JsonNode post(String url, String body, int expected) throws Exception {
            var result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body)).andReturn();
            String text = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(expected, result.getResponse().getStatus(), text);
            return text.isBlank() || !text.trim().startsWith("{") ? null
                    : new com.fasterxml.jackson.databind.ObjectMapper().readTree(text);
        }
    }

    private static String webhook(String paymentId, String status, int amount, String givenId) {
        return "{\"id\":\"evt\",\"type\":\"payment_" + status + "\",\"secret_token\":\"hook-token\",\"data\":"
                + "{\"id\":\"" + paymentId + "\",\"status\":\"" + status + "\",\"amount\":" + amount
                + ",\"currency\":\"SAR\",\"metadata\":{\"givenId\":\"" + givenId + "\"}}}";
    }

    @Test
    void i01_mobileInitialPaymentWithCouponFromPrepareToConfirmAndWebhook() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));

        var prepared = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"save10\"}", 200);
        assertEquals(9_000, prepared.get("amount").asInt(), "المبلغ الذي يمرره التطبيق لـ Moyasar SDK بعد الخصم");
        assertEquals("SAR", prepared.get("currency").asText());
        assertEquals("PREPARED", prepared.get("paymentStatus").asText());
        assertEquals("MOYASAR", prepared.at("/payment/method").asText());
        assertEquals("INITIAL", prepared.at("/payment/stage").asText());
        assertEquals(100.0, prepared.at("/payment/originalAmount").asDouble());
        assertEquals(10.0, prepared.at("/payment/discountAmount").asDouble());
        assertEquals(9_000, prepared.at("/payment/finalAmountHalalah").asInt());
        assertEquals("SAVE10", prepared.at("/payment/couponCode").asText());
        int attempt = prepared.get("paymentAttemptId").asInt();
        String givenId = prepared.get("givenId").asText();
        assertTrue(h.created.isEmpty(), "لا طلب قبل الدفع");
        verify(h.coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());

        moyasarPayment("pay_i1", "paid", 9_000, givenId);
        var confirmed = h.post(PAY + "/mobile/confirm",
                "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_i1\"}", 200);
        assertEquals("PAID", confirmed.get("paymentStatus").asText());
        assertEquals("pay_i1", confirmed.get("paymentId").asText());
        assertEquals(90.0, confirmed.get("totalAmount").asDouble());
        assertEquals("PAID", confirmed.at("/payment/status").asText());
        assertEquals("pay_i1", confirmed.at("/payment/paymentReference").asText());

        // webhook لنفس الدفعة مرتين بعد التأكيد
        h.post(PAY + "/webhook", webhook("pay_i1", "paid", 9_000, givenId), 200);
        h.post(PAY + "/webhook", webhook("pay_i1", "paid", 9_000, givenId), 200);
        // تأكيد مكرر من التطبيق يرجع النتيجة نفسها دون إنشاء طلب ثان
        h.post(PAY + "/mobile/confirm", "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_i1\"}", 200);

        assertEquals(1, h.created.size(), "طلب واحد فقط");
        CarServiceRequest request = h.created.values().iterator().next();
        assertTrue(request.isInitialPaid());
        assertEquals(PaymentStatus.PAID, request.getInitialPaymentStatus());
        assertEquals("pay_i1", request.getPaymentId());
        assertEquals(9_000, request.getInitialPaymentAmountHalalah());
        PaymentIntent intent = intents.get(attempt);
        assertEquals(PaymentStatus.PAID, intent.getPaymentStatus());
        verify(h.coupons, times(1)).recordPaidUsage(eq("SAVE10"), same(owner.getCustomer()), same(request),
                eq(CouponStage.SERVICE), eq("INTENT:" + attempt), eq(10.0), eq(90.0));
    }

    @Test
    void i02_webhookAloneCreatesTheRequestWhenTheAppClosesBeforeConfirm() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        var prepared = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        String givenId = prepared.get("givenId").asText();

        moyasarPayment("pay_i2", "paid", 9_000, givenId);
        h.post(PAY + "/webhook", webhook("pay_i2", "paid", 9_000, givenId), 200);

        assertEquals(1, h.created.size());
        verify(h.coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.SERVICE),
                anyString(), anyDouble(), anyDouble());
    }

    @Test
    void i03_failedOrUnderpaidInitialPaymentCreatesNothing() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        var prepared = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        int attempt = prepared.get("paymentAttemptId").asInt();
        String givenId = prepared.get("givenId").asText();

        moyasarPayment("pay_full", "paid", 10_000, givenId);
        h.post(PAY + "/mobile/confirm", "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_full\"}", 400);
        moyasarPayment("pay_fail", "failed", 9_000, givenId);
        h.post(PAY + "/mobile/confirm", "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_fail\"}", 400);
        h.post(PAY + "/webhook", webhook("pay_fail", "failed", 9_000, givenId), 200);
        // عميل آخر لا يؤكد محاولة غيره
        moyasarPayment("pay_ok", "paid", 9_000, givenId);
        int code = h.mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(PAY + "/mobile/confirm")
                .header("X-Test-User", "other").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_ok\"}")).andReturn().getResponse().getStatus();
        assertTrue(code >= 400);

        assertTrue(h.created.isEmpty());
        // فشل مؤكد من Moyasar يُعلَّم FAILED (التنفيذ في PartPaymentService بمعاملة مستقلة)
        verify((PartPaymentService) ReflectionTestUtils.getField(h.payments, "partPaymentService"))
                .markIntentFailed(attempt, PaymentStatus.FAILED);
        assertNotEquals(PaymentStatus.PAID, intents.get(attempt).getPaymentStatus());
        verify(h.coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void i04_initialWalletPaymentFromBothMobileWalletEndpointsWithoutMoyasar() throws Exception {
        wallet(owner, 20_000);
        InitialHarness h = new InitialHarness(wallets);

        var paid = h.post("/api/v1/tears/wallet/initial", "{\"couponCode\":\"SAVE10\"}", 200);
        assertEquals("WALLET", paid.at("/payment/method").asText());
        assertEquals("INITIAL", paid.at("/payment/stage").asText());
        assertEquals("PAID", paid.at("/payment/status").asText());
        assertEquals(11_000, paid.at("/payment/walletBalanceHalalah").asInt(), "خُصم 90 ر.س بعد الكوبون");
        assertEquals(1, h.created.size());

        // المسار المكافئ /payment/wallet/pay-request، ورصيد غير كافٍ يُرفض دون طلب
        h.post(PAY + "/wallet/pay-request", "{}", 200);
        assertEquals(2_000, walletsByUser.get(owner.getId()).getBalance());
        h.post(PAY + "/wallet/pay-request", "{}", 400);
        assertEquals(2_000, walletsByUser.get(owner.getId()).getBalance(), "لا رصيد سالب");
        assertEquals(2, h.created.size());
        verify(moyasar, never()).exchange(anyString(), any(), any(), eq(Map.class));
        verify(moyasar, never()).postForEntity(anyString(), any(), eq(Map.class));
    }

    @Test
    void i05_swaggerInvoiceCheckoutSendsTheDiscountedAmountToMoyasar() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        when(moyasar.postForEntity(eq("https://api.moyasar.com/v1/invoices"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", "inv_i5", "url", "https://checkout.moyasar.com/inv_i5")));

        var checkout = h.post(PAY + "/checkout", "{\"couponCode\":\"SAVE10\"}", 200);

        @SuppressWarnings({"unchecked", "rawtypes"})
        org.mockito.ArgumentCaptor<HttpEntity<Map<String, Object>>> sent =
                org.mockito.ArgumentCaptor.forClass((Class) HttpEntity.class);
        verify(moyasar).postForEntity(eq("https://api.moyasar.com/v1/invoices"), sent.capture(), eq(Map.class));
        assertEquals(9_000, sent.getValue().getBody().get("amount"), "المبلغ المرسل فعليًا لـ Moyasar");
        assertEquals("https://checkout.moyasar.com/inv_i5", checkout.get("checkoutUrl").asText());
        assertTrue(h.created.isEmpty());
    }

    // ================= القرار الأول: المحاولة المنتهية (الدفعة الأولية، من الـEndpoint) =================

    private static final String EXPIRED_KEY = "PAYMENT_ATTEMPT_EXPIRED_START_NEW";

    private void expire(int attemptId) {
        intents.get(attemptId).setExpiresAt(org.example.tears.Model.TimeUtil.now().minusMinutes(1));
    }

    private PartPaymentService partPayments(InitialHarness h) {
        return (PartPaymentService) ReflectionTestUtils.getField(h.payments, "partPaymentService");
    }

    @Test
    void x05_expiredInitialAttemptCannotBeConfirmedAndANewAttemptWorks() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        var old = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        int oldAttempt = old.get("paymentAttemptId").asInt();
        expire(oldAttempt);

        // Moyasar أكد نجاح دفعة للمحاولة المنتهية: تُرفض مرتين ولا طلب ولا كوبون، وتُعلَّم للمراجعة
        moyasarPayment("pay_late", "paid", 9_000, old.get("givenId").asText());
        for (int i = 0; i < 2; i++) {
            var rejected = h.post(PAY + "/mobile/confirm",
                    "{\"paymentAttemptId\":" + oldAttempt + ",\"paymentId\":\"pay_late\"}", 400);
            assertEquals(EXPIRED_KEY, rejected.get("messageKey").asText());
        }
        assertTrue(h.created.isEmpty(), "الطلب لا يتأكد");
        verify(partPayments(h), times(2)).markPaidAfterExpiry(oldAttempt, "pay_late");
        verify(h.coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());

        // محاولة جديدة: المبلغ والكوبون يُعاد حسابهما (بناء المسودة يتكرر)
        CarServiceRequestService requests = (CarServiceRequestService) ReflectionTestUtils.getField(h.payments, "carServiceRequestService");
        var fresh = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        int freshAttempt = fresh.get("paymentAttemptId").asInt();
        assertNotEquals(oldAttempt, freshAttempt);
        verify(requests, times(2)).buildValidatedRequest(eq(owner), any());
        moyasarPayment("pay_new", "paid", 9_000, fresh.get("givenId").asText());
        h.post(PAY + "/mobile/confirm", "{\"paymentAttemptId\":" + freshAttempt + ",\"paymentId\":\"pay_new\"}", 200);
        h.post(PAY + "/mobile/confirm", "{\"paymentAttemptId\":" + freshAttempt + ",\"paymentId\":\"pay_new\"}", 200);

        assertEquals(1, h.created.size());
        verify(h.coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.SERVICE),
                eq("INTENT:" + freshAttempt), anyDouble(), anyDouble());
    }

    @Test
    void x06_webhookForAnExpiredInitialAttemptIsAcknowledgedButConfirmsNothing() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        var prepared = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        int attempt = prepared.get("paymentAttemptId").asInt();
        String givenId = prepared.get("givenId").asText();
        expire(attempt);
        moyasarPayment("pay_wh", "paid", 9_000, givenId);

        h.post(PAY + "/webhook", webhook("pay_wh", "paid", 9_000, givenId), 200);
        h.post(PAY + "/webhook", webhook("pay_wh", "paid", 9_000, givenId), 200);

        assertTrue(h.created.isEmpty());
        verify(partPayments(h), times(2)).markPaidAfterExpiry(attempt, "pay_wh");
        verify(h.coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void x07_invoiceCallbackForAnExpiredInitialAttemptCreatesNoRequest() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        when(moyasar.postForEntity(eq("https://api.moyasar.com/v1/invoices"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", "inv_x7", "url", "https://checkout.moyasar.com/inv_x7")));
        var checkout = h.post(PAY + "/checkout", "{\"couponCode\":\"SAVE10\"}", 200);
        int attempt = Integer.parseInt(checkout.get("paymentIntentId").asText());
        expire(attempt);
        moyasarInvoice("inv_x7", "paid", 9_000, "pay_inv_x7");

        var rejected = h.post(PAY + "/moyasar/callback", "{\"id\":\"inv_x7\",\"status\":\"paid\"}", 400);

        assertEquals(EXPIRED_KEY, rejected.get("messageKey").asText());
        assertTrue(h.created.isEmpty());
        verify(partPayments(h)).markPaidAfterExpiry(attempt, "pay_inv_x7");
        verify(h.coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    // ======== الدفعة الأولية: الانتهاء بوقت نجاح الدفعة لدى Moyasar ========

    private void moyasarPaymentAt(String paymentId, int amount, String givenId, LocalDateTime paidAtRiyadh) {
        Map<String, Object> payment = new HashMap<>();
        payment.put("id", paymentId);
        payment.put("status", "paid");
        payment.put("amount", amount);
        payment.put("currency", "SAR");
        payment.put("metadata", Map.of("givenId", givenId));
        payment.put("updated_at", paidAtRiyadh.atZone(java.time.ZoneId.of("Asia/Riyadh")).toInstant().toString());
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/payments/" + paymentId), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(payment));
    }

    @Test
    void y05_initialPaymentPaidBeforeExpiryIsConfirmedLateButOnePaidAfterExpiryIsRejected() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        var early = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        int earlyAttempt = early.get("paymentAttemptId").asInt();
        LocalDateTime expiresAt = org.example.tears.Model.TimeUtil.now().minusMinutes(2);
        intents.get(earlyAttempt).setExpiresAt(expiresAt);

        // نجحت قبل الانتهاء: webhook متأخر ثم confirm متأخر = طلب واحد وكوبون مرة واحدة
        moyasarPaymentAt("pay_early", 9_000, early.get("givenId").asText(), expiresAt.minusMinutes(1));
        h.post(PAY + "/webhook", webhook("pay_early", "paid", 9_000, early.get("givenId").asText()), 200);
        h.post(PAY + "/mobile/confirm", "{\"paymentAttemptId\":" + earlyAttempt + ",\"paymentId\":\"pay_early\"}", 200);
        assertEquals(1, h.created.size());
        verify(partPayments(h), never()).markPaidAfterExpiry(anyInt(), anyString());
        verify(h.coupons, times(1)).recordPaidUsage(eq("SAVE10"), any(), any(), eq(CouponStage.SERVICE),
                eq("INTENT:" + earlyAttempt), anyDouble(), anyDouble());

        // نجحت بعد الانتهاء: مرفوضة وتُعلَّم للمراجعة
        var late = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        int lateAttempt = late.get("paymentAttemptId").asInt();
        intents.get(lateAttempt).setExpiresAt(expiresAt);
        moyasarPaymentAt("pay_after", 9_000, late.get("givenId").asText(), expiresAt.plusSeconds(30));
        var rejected = h.post(PAY + "/mobile/confirm",
                "{\"paymentAttemptId\":" + lateAttempt + ",\"paymentId\":\"pay_after\"}", 400);
        assertEquals(EXPIRED_KEY, rejected.get("messageKey").asText());
        verify(partPayments(h)).markPaidAfterExpiry(lateAttempt, "pay_after");
        assertEquals(1, h.created.size());
    }

    @Test
    void y12_initialAttemptAlreadyFlaggedForReviewIsNeverConfirmedLaterAndTheWebhookIsAcknowledged() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        var prepared = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"SAVE10\"}", 200);
        int attempt = prepared.get("paymentAttemptId").asInt();
        String givenId = prepared.get("givenId").asText();
        LocalDateTime expiresAt = org.example.tears.Model.TimeUtil.now().minusMinutes(5);
        PaymentIntent flagged = intents.get(attempt);
        flagged.setExpiresAt(expiresAt);
        // سبق رفضها وتعليمها للمراجعة (قد يكون الاسترداد بدأ)
        flagged.setPaymentStatus(PaymentStatus.EXPIRED);
        flagged.setPricingMessage(PartPaymentService.PAID_AFTER_EXPIRY + "pay_flag");

        // ثم وصل ما يثبت أنها نجحت قبل الانتهاء: لا طلب، والـwebhook يُستلم (200) فلا يعيد Moyasar الإرسال
        moyasarPaymentAt("pay_flag", 9_000, givenId, expiresAt.minusMinutes(1));
        h.post(PAY + "/webhook", webhook("pay_flag", "paid", 9_000, givenId), 200);
        var rejected = h.post(PAY + "/mobile/confirm",
                "{\"paymentAttemptId\":" + attempt + ",\"paymentId\":\"pay_flag\"}", 400);

        assertEquals(EXPIRED_KEY, rejected.get("messageKey").asText());
        assertTrue(h.created.isEmpty());
        verify(h.coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void y06_moyasarPaidAtIsReadFromUpdatedAtInRiyadhTimeAndUnknownFallsBackToArrivalTime() {
        Class<?> svc = PaymentIntentService.class;
        assertEquals(LocalDateTime.of(2026, 12, 12, 10, 5),
                ReflectionTestUtils.invokeMethod(svc, "moyasarPaidAt", Map.of("updated_at", "2026-12-12T07:05:00.000Z")));
        assertEquals(LocalDateTime.of(2026, 12, 12, 10, 5),
                ReflectionTestUtils.invokeMethod(svc, "moyasarPaidAt", Map.of("updated_at", "2026-12-12T10:05:00+03:00")));
        assertNull(ReflectionTestUtils.invokeMethod(svc, "moyasarPaidAt", Map.of("updated_at", "not-a-date")));
        assertNull(ReflectionTestUtils.invokeMethod(svc, "moyasarPaidAt", Map.of("id", "pay_x")));

        // غلاف payment_paid: الأقدم بين وقته و updated_at؛ ويُتجاهل إن سبق إنشاء الدفعة
        Map<String, Object> moved = Map.of("created_at", "2026-12-12T07:00:00Z", "updated_at", "2026-12-12T07:20:00Z");
        assertEquals(LocalDateTime.of(2026, 12, 12, 10, 3),
                ReflectionTestUtils.invokeMethod(svc, "moyasarPaidAt", moved, LocalDateTime.of(2026, 12, 12, 10, 3)));
        assertEquals(LocalDateTime.of(2026, 12, 12, 10, 20),
                ReflectionTestUtils.invokeMethod(svc, "moyasarPaidAt", moved, LocalDateTime.of(2026, 12, 12, 9, 0)));
        assertEquals(LocalDateTime.of(2026, 12, 12, 10, 20),
                ReflectionTestUtils.invokeMethod(svc, "moyasarPaidAt", moved, LocalDateTime.of(2026, 12, 12, 10, 30)));

        PaymentIntent intent = new PaymentIntent();
        intent.setPaymentStatus(PaymentStatus.EXPIRED);
        intent.setType(PaymentIntentType.FINAL_PAYMENT);
        intent.setExpiresAt(LocalDateTime.of(2026, 12, 12, 10, 10));
        assertEquals(false, ReflectionTestUtils.invokeMethod(svc, "attemptExpired", intent, LocalDateTime.of(2026, 12, 12, 10, 9)));
        assertEquals(false, ReflectionTestUtils.invokeMethod(svc, "attemptExpired", intent, LocalDateTime.of(2026, 12, 12, 10, 10)));
        assertEquals(true, ReflectionTestUtils.invokeMethod(svc, "attemptExpired", intent, LocalDateTime.of(2026, 12, 12, 10, 11)));
        // وقت الدفع غير معروف: السلوك الأحوط (EXPIRED أو تجاوز الوقت الحالي)
        assertEquals(true, ReflectionTestUtils.invokeMethod(svc, "attemptExpired", intent, (LocalDateTime) null));
        // محاولة أولية عُلّمت EXPIRED نهائية حتى مع وقت دفع قبل الانتهاء
        intent.setType(PaymentIntentType.REQUEST);
        assertEquals(true, ReflectionTestUtils.invokeMethod(svc, "attemptExpired", intent, LocalDateTime.of(2026, 12, 12, 10, 9)));
    }

    // ================= القرار الثاني: كوبون يغطي 100% من الدفعة الأولية =================

    private static final String FREE_BODY = "{\"couponCode\":\"free100\",\"carId\":5,"
            + "\"appointmentDate\":\"2026-12-20\",\"appointmentTime\":\"10:00:00\"}";

    /** كوبون 100%: السعر بعد الخصم صفر؛ وتسجيل الاستخدام يرجع الكوبون (كما في الإنتاج) ليُربط بالطلب. */
    private InitialHarness freeCouponHarness(WalletService walletService) {
        InitialHarness h = new InitialHarness(walletService);
        h.price = 0.0;
        h.discount = 100.0;
        Coupon free = new Coupon();
        free.setCode("FREE100");
        when(h.coupons.recordPaidUsage(anyString(), any(), any(), any(), anyString(), any(), any()))
                .thenAnswer(i -> {
                    org.example.tears.Model.CouponUsage usage = new org.example.tears.Model.CouponUsage();
                    usage.setCoupon(free);
                    return usage;
                });
        when(h.requestRepo.findFirstByCustomer_IdAndCar_IdAndAppointmentDateAndAppointmentTimeAndInitialTransactionIdStartingWithOrderByIdDesc(
                anyInt(), anyInt(), any(), any(), anyString())).thenAnswer(i -> h.created.values().stream()
                .filter(r -> r.getCustomer().getId().equals(i.getArgument(0))
                        && r.getCar().getId().equals(i.getArgument(1))
                        && r.getAppointmentDate().equals(i.getArgument(2))
                        && r.getAppointmentTime().equals(i.getArgument(3))
                        && r.getInitialTransactionId() != null
                        && r.getInitialTransactionId().startsWith(i.getArgument(4)))
                .findFirst());
        return h;
    }

    private void assertConfirmedByCoupon(InitialHarness h, com.fasterxml.jackson.databind.JsonNode payment) {
        assertEquals(1, h.created.size(), "طلب واحد فقط");
        CarServiceRequest request = h.created.values().iterator().next();
        assertEquals("COUPON", payment.get("method").asText());
        assertEquals("INITIAL", payment.get("stage").asText());
        assertEquals("PAID", payment.get("status").asText());
        assertEquals(0.0, payment.get("finalAmount").asDouble());
        assertEquals(0, payment.get("finalAmountHalalah").asInt());
        assertEquals(100.0, payment.get("originalAmount").asDouble());
        assertEquals(100.0, payment.get("discountAmount").asDouble());
        assertEquals("FREE100", payment.get("couponCode").asText());
        assertEquals(request.getId(), payment.get("requestId").asInt());
        assertEquals("COUPON:REQ:" + request.getId(), payment.get("paymentReference").asText());

        assertEquals(PaymentMethod.COUPON, request.getPaymentMethod(), "طريقة الدفع المخزنة COUPON");
        assertEquals(PaymentMethod.COUPON, request.getInitialPaymentMethod());
        assertTrue(request.isInitialPaid());
        assertEquals(PaymentStatus.PAID, request.getInitialPaymentStatus());
        assertEquals(0.0, request.getInitialPaymentAmount());
        assertEquals(0, request.getInitialPaymentAmountHalalah());
        assertEquals("COUPON:REQ:" + request.getId(), request.getInitialTransactionId());
        assertTrue(intents.isEmpty(), "لا محاولة دفع بمبلغ صفر");
        verifyNoInteractions(moyasar);
        verify(h.coupons, times(1)).recordPaidUsage(eq("FREE100"), same(owner.getCustomer()), same(request),
                eq(CouponStage.SERVICE), eq("COUPON:REQ:" + request.getId()), eq(100.0), eq(0.0));
    }

    @Test
    void c01_mobilePrepareWithAFullCouponConfirmsTheRequestImmediately() throws Exception {
        WalletService walletMock = mock(WalletService.class);
        InitialHarness h = freeCouponHarness(walletMock);

        var confirmed = h.post(PAY + "/mobile/prepare", FREE_BODY, 200);

        assertEquals(0, confirmed.get("amount").asInt());
        assertEquals("PAID", confirmed.get("paymentStatus").asText());
        assertEquals("SAR", confirmed.get("currency").asText());
        assertTrue(confirmed.path("paymentAttemptId").isNull() || confirmed.path("paymentAttemptId").isMissingNode());
        assertTrue(confirmed.path("givenId").isNull() || confirmed.path("givenId").isMissingNode());
        assertConfirmedByCoupon(h, confirmed.get("payment"));
        assertEquals(h.created.keySet().iterator().next(), confirmed.get("orderId").asInt());
        verifyNoInteractions(walletMock);

        // إعادة إرسال الطلب نفسه: يعود الطلب نفسه دون تأكيد أو تسجيل ثانٍ
        var resent = h.post(PAY + "/mobile/prepare", FREE_BODY, 200);
        assertEquals(confirmed.get("orderId").asInt(), resent.get("orderId").asInt());
        assertEquals("COUPON", resent.at("/payment/method").asText());
        assertConfirmedByCoupon(h, resent.get("payment"));
    }

    @Test
    void c02_walletEndpointsWithAFullCouponDoNotTouchTheWallet() throws Exception {
        wallet(owner, 5_000);
        InitialHarness h = freeCouponHarness(wallets);

        var paid = h.post("/api/v1/tears/wallet/initial", FREE_BODY, 200);
        assertConfirmedByCoupon(h, paid.get("payment"));
        assertEquals(5_000, paid.at("/payment/walletBalanceHalalah").asInt());
        // المسار المكافئ + إعادة الإرسال: نفس الطلب
        var again = h.post(PAY + "/wallet/pay-request", FREE_BODY, 200);
        assertEquals(paid.get("id").asInt(), again.get("id").asInt());
        assertConfirmedByCoupon(h, again.get("payment"));

        assertEquals(5_000, walletsByUser.get(owner.getId()).getBalance(), "لم يُخصم شيء");
        assertTrue(transactions.isEmpty());
    }

    @Test
    void c03_swaggerCheckoutWithAFullCouponOpensNoInvoice() throws Exception {
        InitialHarness h = freeCouponHarness(mock(WalletService.class));

        var checkout = h.post(PAY + "/checkout", FREE_BODY, 200);

        assertEquals(0, checkout.get("amount").asInt());
        assertTrue(checkout.path("checkoutUrl").isNull() || checkout.path("checkoutUrl").isMissingNode());
        assertConfirmedByCoupon(h, checkout.get("payment"));
    }

    @Test
    void c04_invalidOrPartialCouponsNeverConfirmWithoutPayment() throws Exception {
        // كوبون غير صالح: السعر كامل والمسار العادي (لا طلب، لا كوبون)
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        h.price = 115.0;
        h.discount = 0.0;
        h.couponValid = false;
        var invalid = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"BAD\"}", 200);
        assertEquals("PREPARED", invalid.get("paymentStatus").asText());
        assertEquals(11_500, invalid.get("amount").asInt());

        // كوبون جزئي: يبقى الدفع عبر Moyasar
        h.price = 40.0;
        h.discount = 60.0;
        h.couponValid = true;
        var partial = h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"HALF\"}", 200);
        assertEquals("PREPARED", partial.get("paymentStatus").asText());
        assertEquals(4_000, partial.get("amount").asInt());

        // سعر صفر دون كوبون صالح: لا تأكيد مجاني
        h.price = 0.0;
        h.discount = 0.0;
        h.couponValid = false;
        h.post(PAY + "/mobile/prepare", "{\"couponCode\":\"BAD\"}", 400);
        h.post(PAY + "/mobile/prepare", "{}", 400);

        assertTrue(h.created.isEmpty());
        verify(h.coupons, never()).recordPaidUsage(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void v01_initialAndTopupAttemptsAreValidForTenMinutes() throws Exception {
        InitialHarness h = new InitialHarness(mock(WalletService.class));
        when(moyasar.postForEntity(eq("https://api.moyasar.com/v1/invoices"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("id", "inv_v1", "url", "https://checkout.moyasar.com/inv_v1")));
        int mobile = h.post(PAY + "/mobile/prepare", "{}", 200).get("paymentAttemptId").asInt();
        int invoice = Integer.parseInt(h.post(PAY + "/checkout", "{}", 200).get("paymentIntentId").asText());
        wallet(owner, 0);
        WalletTopupRequest topup = new WalletTopupRequest();
        topup.setAmount(1_000);
        int topupId = wallets.prepareWalletTopUp(ownerHttp, topup).getPaymentAttemptId();

        assertEquals(10, PaymentIntentService.ATTEMPT_VALIDITY_MINUTES);
        for (int id : List.of(mobile, invoice, topupId)) {
            long seconds = java.time.Duration.between(org.example.tears.Model.TimeUtil.now(),
                    intents.get(id).getExpiresAt()).getSeconds();
            assertTrue(seconds > 9 * 60 && seconds <= 10 * 60, "صلاحية 10 دقائق: " + seconds);
        }
    }

    // ================= إلغاء طلب تأكد بكوبون 100% =================

    @Test
    void r01_cancellingACouponConfirmedRequestClosesTheRefundAtZeroWithoutWalletOrMoyasar() {
        CarServiceRequestService service = mock(CarServiceRequestService.class, CALLS_REAL_METHODS);
        CarServiceRequestRepository repo = mock(CarServiceRequestRepository.class);
        WalletService walletService = mock(WalletService.class);
        RestTemplate gateway = mock(RestTemplate.class);
        ReflectionTestUtils.setField(service, "requestRepository", repo);
        ReflectionTestUtils.setField(service, "walletService", walletService);
        ReflectionTestUtils.setField(service, "notificationService", mock(NotificationService.class));
        ReflectionTestUtils.setField(service, "restTemplate", gateway);

        CarServiceRequest covered = new CarServiceRequest();
        covered.setId(900);
        covered.setOrderNumber("ORD-000900");
        covered.setCustomer(owner.getCustomer());
        covered.setInitialPaid(true);
        covered.setInitialPaymentStatus(PaymentStatus.PAID);
        covered.setInitialPaymentAmountHalalah(0);
        covered.setInitialTransactionId("COUPON:REQ:900");

        service.refundInitialPayment(covered, org.example.tears.Enums.RefundMethod.WALLET);

        assertTrue(covered.isRefunded());
        assertEquals(org.example.tears.Enums.RefundStatus.REFUNDED, covered.getRefundStatus());
        assertEquals(0, covered.getRefundAmountHalalah());
        assertEquals(PaymentStatus.REFUNDED, covered.getInitialPaymentStatus());
        verifyNoInteractions(walletService, gateway);

        // طلب مدفوع عادي بمبلغ صفر (ليس كوبون) يبقى مرفوضًا كما كان
        CarServiceRequest broken = new CarServiceRequest();
        broken.setCustomer(owner.getCustomer());
        broken.setInitialPaid(true);
        broken.setInitialPaymentAmountHalalah(0);
        broken.setInitialTransactionId("pay_123");
        assertThrows(ApiException.class,
                () -> service.refundInitialPayment(broken, org.example.tears.Enums.RefundMethod.WALLET));
        verifyNoInteractions(walletService, gateway);
    }


    private PaymentIntentService paymentService() {
        return paymentService(mock(WalletService.class));
    }

    private PaymentIntentService paymentService(WalletService walletService) {
        PaymentIntentService service = new PaymentIntentService(intentRepo, mock(CarServiceRequestRepository.class),
                mock(CarServiceRequestService.class), mock(NotificationService.class),
                mock(RequestApprovalRepository.class), mock(RequestReportRepository.class),
                mock(RequestMapper.class), auth, walletService, mock(SocketService.class),
                mock(AppointmentService.class), mock(CouponService.class), mock(PartPaymentService.class),
                mock(RealtimeEventService.class));
        ReflectionTestUtils.setField(service, "restTemplate", moyasar);
        ReflectionTestUtils.setField(service, "secretKey", "sk_test");
        return service;
    }

    private void wallet(User user, int balance) {
        Wallet w = new Wallet();
        w.setId(user.getId() + 1000);
        w.setUser(user);
        w.setBalance(balance);
        w.setCreatedAt(LocalDateTime.now());
        walletsByUser.put(user.getId(), w);
    }

    private void moyasarPayment(String paymentId, String status, int amount, String givenId) {
        Map<String, Object> payment = new HashMap<>();
        payment.put("id", paymentId);
        payment.put("status", status);
        payment.put("amount", amount);
        payment.put("currency", "SAR");
        payment.put("metadata", Map.of("givenId", givenId));
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/payments/" + paymentId), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(payment));
    }

    private void moyasarInvoice(String invoiceId, String status, int amount, String paymentId) {
        Map<String, Object> invoice = new HashMap<>();
        invoice.put("id", invoiceId);
        invoice.put("status", status);
        invoice.put("amount", amount);
        invoice.put("currency", "SAR");
        invoice.put("payments", List.of(Map.of("id", paymentId, "status", "paid", "amount", amount, "currency", "SAR")));
        when(moyasar.exchange(eq("https://api.moyasar.com/v1/invoices/" + invoiceId), eq(HttpMethod.GET),
                any(HttpEntity.class), eq(Map.class))).thenReturn(ResponseEntity.ok(invoice));
    }

    private static ConfirmMobilePaymentRequest confirm(Integer attemptId, String paymentId) {
        ConfirmMobilePaymentRequest dto = new ConfirmMobilePaymentRequest();
        dto.setPaymentAttemptId(attemptId);
        dto.setPaymentId(paymentId);
        return dto;
    }

    private static User user(int id, int customerId) {
        User user = new User();
        user.setId(id);
        user.setRole(UserRole.CUSTOMER);
        user.setPhoneNumber("05000000" + id);
        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);
        user.setCustomer(customer);
        return user;
    }
}
