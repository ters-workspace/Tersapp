
package org.example.tears.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Enums.*;
import org.example.tears.InpDTO.CreateRequestStepDto;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.OutDTO.RequestResponseDto;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.PaymentIntentRepository;
import org.example.tears.Repository.RequestApprovalRepository;
import org.example.tears.Repository.RequestReportRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentIntentService {

    private final PaymentIntentRepository paymentIntentRepository;
    private final CarServiceRequestRepository requestRepository;

    @Lazy
    private final CarServiceRequestService carServiceRequestService;

    private final NotificationService notificationService;
    private final RequestApprovalRepository approvalRepo;
    private final RequestReportRepository reportRepo;
    private final RequestMapper requestMapper;
    private final AuthService authService;
    private final WalletService walletService;
    private final SocketService socketService;
    private final RestTemplate restTemplate = new RestTemplate();
    private final AppointmentService appointmentService;
    private final CouponService couponService;
    private final PartPaymentService partPaymentService;
    private final RealtimeEventService realtimeEvents;

    @Value("${moyasar.secret-key}")
    private String secretKey;

    @Value("${moyasar.callback-url}")
    private String callbackUrl;

    @Value("${moyasar.success-url}")
    private String successUrl;

    @Value("${moyasar.back-url}")
    private String backUrl;

    @Value("${moyasar.webhook.token}")
    private String webhookToken;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // إنشاء فاتورة دفع خارجية لإنشاء الطلب
    @Transactional
    public CheckoutResponse createCheckout(
            HttpServletRequest request,
            CreateRequestStepDto dto
    ) {
        User user = authService.getAuthenticatedUser(request);

        // كوبون يغطي الدفعة الأولية كاملة (أو إعادة إرسال طلب تأكد به): تأكيد مباشر دون Moyasar ودون محفظة
        CarServiceRequest byCoupon = couponConfirmedResend(user, dto);
        CarServiceRequest draft = byCoupon != null ? null
                : carServiceRequestService.buildValidatedRequest(user, dto);
        if (byCoupon == null) {
            byCoupon = confirmIfCouponCoversInitial(user, dto, draft);
        }
        if (byCoupon != null) {
            CheckoutResponse covered = new CheckoutResponse(null, null, null, 0);
            covered.setPayment(couponInitialSummary(byCoupon, dto.getCouponCode()));
            return covered;
        }

        PaymentIntent intent = new PaymentIntent();

        // تحديد نوع محاولة الدفع لإنشاء طلب جديد
        intent.setType(PaymentIntentType.REQUEST);

        intent.setCustomer(user.getCustomer());
        intent.setCar(draft.getCar());
        intent.setServiceOption(draft.getServiceOption());
        intent.setProblemDescription(draft.getProblemDescription());
        intent.setAppointmentDate(draft.getAppointmentDate());
        intent.setAppointmentTime(draft.getAppointmentTime());
        intent.setHydraulicTruck(draft.isHydraulicTruck());
        intent.setLocation(draft.getLocation());
        intent.setCouponCode(dto.getCouponCode());
        intent.setPaymentMethod(draft.getPaymentMethod());

        intent.setInitialPaymentAmount(draft.getEstimatedPrice());
        intent.setInitialPaymentAmountHalalah(
                (int) Math.round(draft.getEstimatedPrice() * 100)
        );
        intent.setInitialPaymentMethod(draft.getPaymentMethod());
        intent.setInitialPaymentStatus(PaymentStatus.INITIATED);

        intent.setEstimatedPrice(draft.getEstimatedPrice());
        intent.setOriginalPrice(draft.getOriginalPrice());
        intent.setDiscount(draft.getDiscount());
        intent.setVatAmount(draft.getVatAmount());
        intent.setCouponValid(draft.getCouponValid());
        intent.setPricingMessage(draft.getPricingMessage());

        intent.setPaymentStatus(PaymentStatus.INITIATED);
        intent.setExpiresAt(TimeUtil.now().plusMinutes(ATTEMPT_VALIDITY_MINUTES));
        intent.setCreatedAt(TimeUtil.now());

        paymentIntentRepository.save(intent);

        int amountHalalah =
                (int) Math.round(draft.getEstimatedPrice() * 100);

        Map<String, Object> body = new HashMap<>();
        body.put("amount", amountHalalah);
        body.put("currency", "SAR");
        body.put("description", "Request #" + intent.getId());
        body.put("callback_url", callbackUrl);
        body.put("success_url", successUrl);
        body.put("back_url", backUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "https://api.moyasar.com/v1/invoices",
                new HttpEntity<>(body, headers),
                Map.class
        );

        Map data = response.getBody();

        if (data == null || data.get("id") == null || data.get("url") == null) {
            throw new ApiException("Invalid Moyasar invoice response");
        }

        String invoiceId = data.get("id").toString();
        String checkoutUrl = data.get("url").toString();

        intent.setInvoiceId(invoiceId);
        intent.setCheckoutUrl(checkoutUrl);

        paymentIntentRepository.save(intent);

        return new CheckoutResponse(
                intent.getId().toString(),
                invoiceId,
                checkoutUrl,
                amountHalalah
        );
    }

    // الدفع عن طريق المحفظة لإنشاء الطلب
    @Transactional
    public RequestResponseDto payRequestWithWallet(
            HttpServletRequest request,
            CreateRequestStepDto dto
    ) {
        User user = authService.getAuthenticatedUser(request);

        // كوبون يغطي الدفعة الأولية كاملة (أو إعادة إرسال طلب تأكد به): تأكيد مباشر دون Moyasar ودون محفظة
        CarServiceRequest byCoupon = couponConfirmedResend(user, dto);
        CarServiceRequest req = byCoupon != null ? null
                : carServiceRequestService.buildValidatedRequest(user, dto);
        if (byCoupon == null) {
            byCoupon = confirmIfCouponCoversInitial(user, dto, req);
        }
        if (byCoupon != null) {
            RequestResponseDto covered = carServiceRequestService.toResponseDto(byCoupon);
            PaymentSummaryDto summary = couponInitialSummary(byCoupon, dto.getCouponCode());
            summary.setWalletBalanceHalalah(walletService.balanceHalalah(user)); // لم يُخصم شيء
            covered.setPayment(summary);
            return covered;
        }

        if (req.getEstimatedPrice() == null
                || req.getEstimatedPrice() <= 0) {
            throw new ApiException("لا يوجد مبلغ للدفع");
        }

        int amountHalalah = (int) Math.round(
                req.getEstimatedPrice() * 100
        );

        // منع الخصم المكرر: مع ترويسة Idempotency-Key يُرفض الطلب الثاني بنفس المفتاح (409)
        // حتى لو وصل متزامنًا (الفحص بعد قفل المحفظة). بدونها يبقى السلوك السابق.
        String idempotencyKey = request.getHeader("Idempotency-Key");
        String walletRef = idempotencyKey != null && !idempotencyKey.isBlank()
                ? "REQ-IDEM:" + user.getId() + ":" + idempotencyKey.trim()
                : "REQ-" + UUID.randomUUID().toString().substring(0, 8);
        if (walletRef.length() > 120) {
            throw new ApiException("البيانات المدخلة غير صحيحة");
        }

        walletService.payFromWallet(
                user,
                amountHalalah,
                walletRef
        );

        req.setPaymentMethod(PaymentMethod.WALLET);
        req.setInitialPaid(true);
        req.setInitialPaymentMethod(PaymentMethod.WALLET);
        req.setInitialPaymentStatus(PaymentStatus.PAID);
        req.setInitialPaymentAmount(req.getEstimatedPrice());
        req.setInitialPaymentAmountHalalah(amountHalalah);
        req.setRemainingAmount(0.0);

        User customerUser = req.getCustomer().getUser();

        if (customerUser.getTestTechnician() != null) {
            req.setAssignedTechnician(customerUser.getTestTechnician());
        }

        req.setCustomerStatus(CustomerRequestStatus.REQUEST_CREATED);
        req.setStaffStatus(StaffRequestStatus.NEW);
        req.setStage(WorkflowStage.NEW_REQUEST);
        req.setCreatedAt(TimeUtil.now());
        req.setLastUpdated(TimeUtil.now());

        CarServiceRequest savedRequest = requestRepository.save(req);

        savedRequest.setOrderNumber(
                String.format("ORD-%06d", savedRequest.getId())
        );

        savedRequest = requestRepository.save(savedRequest);

        // إشعار جميع الأدمن النشطين بإنشاء الطلب
        notificationService.notifyActiveAdminsAboutNewRequest(savedRequest);

        // تحديث طلبات العميل
        socketService.send(
                "/topic/current-orders/"
                        + savedRequest.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(savedRequest)
        );

        // تحديث المواعيد المتاحة
        socketService.send(
                "/topic/availability",
                appointmentService.getAllAvailability()
        );

        // إشعار العميل
        recordInitialCoupon(savedRequest, dto.getCouponCode(), savedRequest.getCouponValid(),
                savedRequest.getDiscount(), "WALLET-INITIAL:" + savedRequest.getId());
        notifyInitialPaymentCustomer(savedRequest);

        RequestResponseDto response = carServiceRequestService.toResponseDto(savedRequest);
        PaymentSummaryDto summary = new PaymentSummaryDto();
        summary.setMethod(PaymentSummaryDto.METHOD_WALLET);
        summary.setStage("INITIAL");
        summary.setOriginalAmount(savedRequest.getOriginalPrice());
        summary.setDiscountAmount(savedRequest.getDiscount());
        summary.setFinalAmount(savedRequest.getEstimatedPrice());
        summary.setFinalAmountHalalah(amountHalalah);
        summary.setCouponCode(Boolean.TRUE.equals(savedRequest.getCouponValid()) && dto.getCouponCode() != null
                ? dto.getCouponCode().trim().toUpperCase() : null);
        summary.setStatus(PaymentStatus.PAID.name());
        summary.setPaymentReference(walletRef);
        summary.setWalletBalanceHalalah(walletService.balanceHalalah(user));
        response.setPayment(summary);
        return response;
    }

    // الدفع النهائي عن طريق المحفظة: للقطع المعتمدة غير المدفوعة في الإصدار الحالي فقط
    @Transactional
    public RequestResponseDto payFinalWithWallet(
            Integer requestId,
            HttpServletRequest httpRequest
    ) {
        return payFinalWithWallet(requestId, null, httpRequest);
    }

    /**
     * دفعة القطع من المحفظة مع كوبون اختياري: الخصم يُطبَّق أولًا ثم يُخصم المبلغ النهائي من المحفظة.
     * كل الخطوات في معاملة واحدة: نقص الرصيد يلغي كل شيء (لا محاولة، ولا استخدام كوبون).
     */
    @Transactional
    public RequestResponseDto payFinalWithWallet(
            Integer requestId,
            String couponCode,
            HttpServletRequest httpRequest
    ) {
        User user = authService.getAuthenticatedUser(httpRequest);

        CarServiceRequest request =
                requestRepository.findByIdForUpdate(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        assertRequestOwner(request, user);

        String normalizedCode = finalCouponCode(request, couponCode, user);
        PartPaymentService.Payable payable = partPaymentService.selectPayable(request, normalizedCode);
        if (payable.reusableIntent() != null) {
            throw new ApiException("توجد عملية دفع قائمة لهذه القطع؛ أكملها أو انتظر انتهاء صلاحيتها");
        }

        CouponCalculationResponse calc = applyCheckoutCoupon(request, payable, normalizedCode, user);
        if (calc.getFinalPrice() <= 0) {
            PaymentIntent covered = settleFinalByCoupon(request, user, payable, calc, normalizedCode);
            RequestResponseDto dto = carServiceRequestService.toResponseDto(request);
            dto.setPayment(PaymentSummaryDto.of(covered, PaymentSummaryDto.METHOD_COUPON, "FINAL"));
            return dto;
        }

        PaymentIntent paidIntent = newFinalIntent(user, payable, calc, normalizedCode, PaymentMethod.WALLET);

        // الخصم من المحفظة أولًا: إن فشل (رصيد غير كافٍ) لا يُنشأ أي سجل ولا يُسجَّل الكوبون.
        // مرجع فريد لكل دفعة (المرجع السابق FINAL-{orderNumber} كان يتكرر بين دفعات القطع)
        String walletRef = "FINAL-" + request.getOrderNumber() + ":" + UUID.randomUUID().toString().substring(0, 8);
        walletService.payFromWallet(user, paidIntent.getInitialPaymentAmountHalalah(), walletRef);

        paidIntent = paymentIntentRepository.save(paidIntent);
        partPaymentService.attachItems(paidIntent, request, payable);

        // المحفظة مصدر موثوق داخلي: تأكيد السداد فورًا (ويُسجَّل استخدام الكوبون هناك)
        finalizePartPayment(paidIntent, request, walletRef);

        RequestResponseDto dto = carServiceRequestService.toResponseDto(request);
        PaymentSummaryDto summary = PaymentSummaryDto.of(paidIntent, PaymentSummaryDto.METHOD_WALLET, "FINAL");
        summary.setWalletBalanceHalalah(walletService.balanceHalalah(user));
        dto.setPayment(summary);
        return dto;
    }

    // الرد على فاتورة الدفع الخارجي لإنشاء الطلب
    @Transactional
    public RequestResponseDto handleInvoiceCallback(
            Map<String, Object> payload
    ) {
        if (payload == null
                || payload.get("id") == null
                || payload.get("status") == null) {
            throw new ApiException("Invalid invoice callback payload");
        }

        String invoiceId = payload.get("id").toString();
        String status = payload.get("status").toString();

        PaymentIntent intent = paymentIntentRepository
                .findByInvoiceId(invoiceId)
                .orElseThrow(() ->
                        new ApiException("Payment intent not found"));

        if (intent.getType() == PaymentIntentType.FINAL_PAYMENT) {
            throw new ApiException("This invoice is for final payment");
        }

        validateIntentLinks(intent);

        if (!"paid".equalsIgnoreCase(status)) {
            // لا يُوثق بحالة الإشعار وحدها: فشل/إلغاء مؤكد من Moyasar يُحفظ (معاملة مستقلة) ثم يُعاد الخطأ كما كان
            String gatewayStatus = fetchInvoiceStatus(invoiceId);
            if ("failed".equalsIgnoreCase(gatewayStatus) || "canceled".equalsIgnoreCase(gatewayStatus)
                    || "cancelled".equalsIgnoreCase(gatewayStatus)) {
                partPaymentService.markIntentFailed(intent.getId(), PaymentStatus.FAILED);
            } else if ("expired".equalsIgnoreCase(gatewayStatus)) {
                partPaymentService.markIntentFailed(intent.getId(), PaymentStatus.EXPIRED);
            }
            if (!"paid".equalsIgnoreCase(gatewayStatus)) {
                throw new ApiException("Payment failed");
            }
        }

        InvoicePayment invoicePayment = resolveInvoicePayment(invoiceId, intent);
        String paymentId = invoicePayment.id();

        // قفل المحاولة: تكرار callback متزامن (أو مع webhook) لا ينشئ طلبين
        intent = paymentIntentRepository.findByIdForUpdate(intent.getId())
                .orElseThrow(() -> new ApiException("Payment intent not found"));

        // منع إنشاء الطلب مرتين عند تكرار callback
        if (intent.getServiceRequest() != null) {
            return carServiceRequestService.toResponseDto(
                    intent.getServiceRequest()
            );
        }

        // دفعة الفاتورة بعد انتهاء المحاولة مرفوضة (تُعلَّم للمراجعة بمعاملة مستقلة)؛ قبل الانتهاء تُقبل
        rejectIfExpired(intent, paymentId, invoicePayment.paidAt());

        CarServiceRequest req = new CarServiceRequest();

        req.setCustomer(intent.getCustomer());
        req.setCar(intent.getCar());
        req.setServiceOption(intent.getServiceOption());
        req.setProblemDescription(intent.getProblemDescription());
        req.setAppointmentDate(intent.getAppointmentDate());
        req.setAppointmentTime(intent.getAppointmentTime());
        req.setHydraulicTruck(intent.getHydraulicTruck());
        req.setLocation(intent.getLocation());

        req.setPaymentMethod(intent.getPaymentMethod());
        req.setInitialPaid(true);
        req.setInitialPaymentMethod(intent.getPaymentMethod());
        req.setInitialPaymentStatus(PaymentStatus.PAID);
        req.setInitialPaymentAmount(intent.getEstimatedPrice());

        req.setInitialPaymentAmountHalalah(
                (int) Math.round(intent.getEstimatedPrice() * 100)
        );

        req.setRemainingAmount(0.0);
        req.setEstimatedPrice(intent.getEstimatedPrice());
        req.setOriginalPrice(intent.getOriginalPrice());
        req.setDiscount(intent.getDiscount());
        req.setVatAmount(intent.getVatAmount());
        req.setCouponValid(intent.getCouponValid());
        req.setPricingMessage(intent.getPricingMessage());

        User customerUser = req.getCustomer().getUser();

        if (customerUser.getTestTechnician() != null) {
            req.setAssignedTechnician(customerUser.getTestTechnician());
        }

        req.setCustomerStatus(CustomerRequestStatus.REQUEST_CREATED);
        req.setStaffStatus(StaffRequestStatus.NEW);
        req.setStage(WorkflowStage.NEW_REQUEST);
        req.setLastUpdated(TimeUtil.now());
        req.setCreatedAt(TimeUtil.now());

        CarServiceRequest savedRequest = requestRepository.save(req);

        savedRequest.setOrderNumber(
                String.format("ORD-%06d", savedRequest.getId())
        );

        savedRequest.setInitialTransactionId(paymentId);
        savedRequest.setPaymentId(paymentId);

        savedRequest = requestRepository.save(savedRequest);

        intent.setServiceRequest(savedRequest);
        intent.setPaymentStatus(PaymentStatus.PAID);
        intent.setPaymentId(paymentId);
        intent.setPaidAt(TimeUtil.now());

        paymentIntentRepository.save(intent);

        // إشعار جميع الأدمن النشطين بإنشاء الطلب
        notificationService.notifyActiveAdminsAboutNewRequest(savedRequest);

        socketService.send(
                "/topic/current-orders/"
                        + savedRequest.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(savedRequest)
        );

        socketService.send(
                "/topic/availability",
                appointmentService.getAllAvailability()
        );

        recordInitialCoupon(savedRequest, intent.getCouponCode(), intent.getCouponValid(),
                intent.getDiscount(), "INTENT:" + intent.getId());
        notifyInitialPaymentCustomer(savedRequest);

        return carServiceRequestService.toResponseDto(savedRequest);
    }

    @Transactional
    public RequestResponseDto getPaymentResult(
            Integer paymentIntentId,
            HttpServletRequest httpRequest
    ) {
        User user = authService.getAuthenticatedUser(httpRequest);
        PaymentIntent intent = paymentIntentRepository.findById(paymentIntentId)
                .orElseThrow(() ->
                        new ApiException("Payment intent not found"));

        validateIntentOwner(intent, user);

        if (intent.getPaymentStatus() != PaymentStatus.PAID) {
            throw new ApiException("Payment is not completed yet");
        }

        CarServiceRequest request = getIntentRequest(intent);
        if (request == null) {
            throw new ApiException("Request was not created yet");
        }

        return carServiceRequestService.toResponseDto(request);
    }

    // إنشاء فاتورة الدفع للقطع المعتمدة غير المدفوعة
    @Transactional
    public CheckoutResponse createFinalCheckout(
            Integer requestId,
            HttpServletRequest httpRequest
    ) {
        return createFinalCheckout(requestId, null, httpRequest);
    }

    @Transactional
    public CheckoutResponse createFinalCheckout(
            Integer requestId,
            String couponCode,
            HttpServletRequest httpRequest
    ) {
        User user = authService.getAuthenticatedUser(httpRequest);

        CarServiceRequest request =
                requestRepository.findByIdForUpdate(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        assertRequestOwner(request, user);

        String normalizedCode = couponCode == null || couponCode.isBlank()
                ? null : couponCode.trim().toUpperCase();
        normalizedCode = effectiveFinalCouponCode(request, normalizedCode, user);

        PartPaymentService.Payable payable = partPaymentService.selectPayable(request, normalizedCode);

        // إعادة الطلب أثناء محاولة قائمة لنفس القطع: نفس الفاتورة بدل محاولة مكررة
        PaymentIntent active = payable.reusableIntent();
        if (active != null) {
            if (active.getCheckoutUrl() == null) {
                throw new ApiException("توجد عملية دفع قائمة داخل التطبيق لهذه القطع؛ أكملها أو انتظر انتهاء صلاحيتها");
            }
            return new CheckoutResponse(
                    active.getId().toString(), active.getInvoiceId(),
                    active.getCheckoutUrl(), active.getInitialPaymentAmountHalalah()
            );
        }

        CouponCalculationResponse calc = applyCheckoutCoupon(request, payable, normalizedCode, user);
        double payableAmount = calc.getFinalPrice();
        if (payableAmount <= 0) {
            // الكوبون غطّى المبلغ كاملًا: تأكيد بدون بوابة (لا Moyasar ولا محفظة)
            PaymentIntent covered = settleFinalByCoupon(request, user, payable, calc, normalizedCode);
            CheckoutResponse done = new CheckoutResponse(covered.getId().toString(), null, null, 0);
            done.setPayment(PaymentSummaryDto.of(covered, PaymentSummaryDto.METHOD_COUPON, "FINAL"));
            return done;
        }

        PaymentIntent intent = newFinalIntent(user, payable, calc, normalizedCode, request.getPaymentMethod());
        int amountHalalah = intent.getInitialPaymentAmountHalalah();

        // لا تُعتبر القطع مدفوعة هنا؛ التأكيد في callback/webhook بعد تحقق Moyasar.
        intent.setExpiresAt(TimeUtil.now().plusMinutes(ATTEMPT_VALIDITY_MINUTES));

        intent = paymentIntentRepository.save(intent);
        partPaymentService.attachItems(intent, request, payable);

        Map<String, Object> body = new HashMap<>();
        body.put("amount", amountHalalah);
        body.put("currency", "SAR");
        body.put("description",
                "Final Payment - Request #" + request.getOrderNumber()
                        + " - Report v" + payable.report().getVersion());
        body.put("callback_url", callbackUrl);
        body.put("success_url", successUrl);
        body.put("back_url", backUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "https://api.moyasar.com/v1/invoices",
                new HttpEntity<>(body, headers),
                Map.class
        );

        Map data = response.getBody();

        if (data == null || data.get("id") == null || data.get("url") == null) {
            throw new ApiException("Invalid Moyasar invoice response");
        }

        intent.setInvoiceId(data.get("id").toString());
        intent.setCheckoutUrl(data.get("url").toString());

        paymentIntentRepository.save(intent);

        CheckoutResponse checkout = new CheckoutResponse(
                intent.getId().toString(),
                intent.getInvoiceId(),
                intent.getCheckoutUrl(),
                amountHalalah
        );
        checkout.setPayment(PaymentSummaryDto.of(intent, PaymentSummaryDto.METHOD_MOYASAR, "FINAL"));
        return checkout;
    }

    /**
     * محاولة دفع قطع جديدة بمبلغ يحسبه الخادم (القطع المعتمدة غير المدفوعة − خصم الكوبون).
     * الكوبون يُحفظ على المحاولة ويُسجَّل استخدامه في finalizePartPayment بعد نجاح الدفع فقط.
     */
    private PaymentIntent newFinalIntent(User user, PartPaymentService.Payable payable,
                                         CouponCalculationResponse calc, String normalizedCode,
                                         PaymentMethod method) {
        PaymentIntent intent = new PaymentIntent();
        intent.setType(PaymentIntentType.FINAL_PAYMENT);
        intent.setCustomer(user.getCustomer());
        intent.setServiceRequest(null);
        intent.setReport(payable.report());
        intent.setPaymentMethod(method);
        intent.setCouponCode(normalizedCode);
        intent.setOriginalPrice(calc.getOriginalPrice());
        intent.setDiscount(calc.getDiscountAmount());
        intent.setVatAmount(calc.getVatAmount());
        intent.setCouponValid(normalizedCode != null);
        double payableAmount = Math.max(0, calc.getFinalPrice());
        intent.setInitialPaymentAmount(payableAmount);
        intent.setInitialPaymentAmountHalalah((int) Math.round(payableAmount * 100));
        intent.setPaymentStatus(PaymentStatus.INITIATED);
        intent.setCreatedAt(TimeUtil.now());
        return intent;
    }

    /**
     * دفعة قطع غطّاها الكوبون بالكامل (قرار المالك: تأكيد بدون بوابة):
     * القطع تُعتمد مدفوعة بمبلغ 0 ويُسجَّل استخدام الكوبون، دون Moyasar ودون خصم من المحفظة.
     */
    private PaymentIntent settleFinalByCoupon(CarServiceRequest request, User user,
                                              PartPaymentService.Payable payable,
                                              CouponCalculationResponse calc, String normalizedCode) {
        if (normalizedCode == null) {
            throw new ApiException("لا يوجد مبلغ مستحق بعد تطبيق الخصم");
        }
        // طريقة الدفع COUPON (تتطلب سكربت 08: أعمدة طريقة الدفع VARCHAR)
        PaymentIntent intent = newFinalIntent(user, payable, calc, normalizedCode, PaymentMethod.COUPON);
        intent = paymentIntentRepository.save(intent);
        partPaymentService.attachItems(intent, request, payable);
        finalizePartPayment(intent, request, "COUPON:" + intent.getId());
        return intent;
    }

    /** كوبون دفعة التقرير المطبّق فعليًا (المدخل، أو كوبون الدفعة الأولية إن كان صالحًا). */
    private String finalCouponCode(CarServiceRequest request, String couponCode, User user) {
        String normalizedCode = couponCode == null || couponCode.isBlank()
                ? null : couponCode.trim().toUpperCase();
        return effectiveFinalCouponCode(request, normalizedCode, user);
    }

    @Transactional
    public CouponCalculationResponse previewFinalPaymentCoupon(
            Integer requestId, String couponCode, HttpServletRequest httpRequest) {
        User user = authService.getAuthenticatedUser(httpRequest);
        CarServiceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        assertRequestOwner(request, user);
        PartPaymentService.Payable payable = partPaymentService.previewPayable(request);
        String normalizedCode = couponCode == null || couponCode.isBlank()
                ? null : couponCode.trim().toUpperCase();
        normalizedCode = effectiveFinalCouponCode(request, normalizedCode, user);
        return applyCheckoutCoupon(request, payable, normalizedCode, user);
    }

    /** معاينة مبلغ الدفع للقطع المعتمدة غير المدفوعة (مع كوبون الدفع اختياريًا). لا يُنشئ أي سجل. */
    @Transactional
    public PartPaymentPreviewDto previewPartPayment(
            Integer requestId, String couponCode, HttpServletRequest httpRequest) {
        User user = authService.getAuthenticatedUser(httpRequest);
        CarServiceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        assertRequestOwner(request, user);
        PartPaymentService.Payable payable = partPaymentService.previewPayable(request);
        String normalizedCode = couponCode == null || couponCode.isBlank()
                ? null : couponCode.trim().toUpperCase();
        normalizedCode = effectiveFinalCouponCode(request, normalizedCode, user);
        CouponCalculationResponse calc = applyCheckoutCoupon(request, payable, normalizedCode, user);

        PartPaymentPreviewDto dto = new PartPaymentPreviewDto();
        dto.setRequestId(request.getId());
        dto.setReportId(payable.report().getId());
        dto.setReportVersion(payable.report().getVersion());
        dto.setParts(payable.parts().stream().map(s -> PartApprovalService.toItem(s, true)).toList());
        dto.setSubtotal(payable.amount().subtotal());
        dto.setDiscount(payable.amount().discount());
        dto.setVat(payable.amount().vat());
        dto.setTotal(payable.amount().total());
        dto.setCouponCode(normalizedCode);
        dto.setCouponDiscount(calc.getDiscountAmount());
        dto.setPayable(calc.getFinalPrice());
        dto.setPayableHalalah((int) Math.round(calc.getFinalPrice() * 100));
        return dto;
    }

    /** كوبون الدفع (اختياري) فوق مبلغ القطع المعتمدة، بنفس الحساب السابق للدفعة النهائية. */
    private CouponCalculationResponse applyCheckoutCoupon(CarServiceRequest request,
                                                          PartPaymentService.Payable payable,
                                                          String normalizedCode,
                                                          User user) {
        double original = payable.amount().total();
        if (original <= 0) {
            throw new ApiException("لا يوجد مبلغ للدفع");
        }
        double discount = 0;
        if (normalizedCode != null) {
            double couponSubtotal = Math.max(0, payable.amount().subtotal() - payable.amount().discount());
            // دفعة التقرير: كوبون مرحلة REPORT أو BOTH فقط (KAN-136 / KAN-139)
            Coupon coupon = couponService.validate(normalizedCode, couponSubtotal,
                    request.getServiceOption(), user.getCustomer(), CouponStage.REPORT);
            discount = couponService.calculateDiscountAmount(coupon, original);
        }
        double finalPrice = RepairCycleService.round(Math.max(0, original - discount));
        double finalVat = RepairCycleService.round(finalPrice * 0.15 / 1.15);
        return new CouponCalculationResponse(normalizedCode != null,
                normalizedCode != null ? "تم تطبيق الخصم" : "المبلغ المستحق للقطع المعتمدة",
                original, finalVat, RepairCycleService.round(finalPrice - finalVat),
                RepairCycleService.round(discount), finalPrice);
    }

    /**
     * كوبون دفعة التقرير: الكود المدخل إن وُجد؛ وإلا يُجرَّب كوبون الدفعة الأولية إذا كان ما زال صالحًا
     * ومسموحًا لمرحلة التقرير (لا يمر oneTimePerUser المستخدم سابقًا). غير الصالح = بدون كوبون، بلا خطأ.
     */
    String effectiveFinalCouponCode(CarServiceRequest request, String normalizedCode, User user) {
        if (normalizedCode != null) {
            return normalizedCode;
        }
        Coupon initial = request.getCoupon();
        if (initial == null || initial.getCode() == null || user == null || user.getCustomer() == null) {
            return null;
        }
        try {
            PartPaymentService.Payable payable = partPaymentService.previewPayable(request);
            double couponSubtotal = Math.max(0, payable.amount().subtotal() - payable.amount().discount());
            couponService.validate(initial.getCode(), couponSubtotal, request.getServiceOption(),
                    user.getCustomer(), CouponStage.REPORT);
            return initial.getCode().trim().toUpperCase();
        } catch (ApiException notApplicable) {
            return null;
        }
    }

    /**
     * تسجيل كوبون الدفعة الأولية بعد نجاح الدفع فقط (لم يكن يُسجَّل سابقًا)، وربطه بالطلب
     * ليُجرَّب لاحقًا في دفعة التقرير. paymentRef يمنع التكرار مع callback/webhook.
     */
    private void recordInitialCoupon(CarServiceRequest request, String couponCode, Boolean couponValid,
                                     Double discount, String paymentRef) {
        if (request == null || couponCode == null || couponCode.isBlank()
                || !Boolean.TRUE.equals(couponValid) || discount == null || discount <= 0) {
            return;
        }
        CouponUsage usage = couponService.recordPaidUsage(couponCode, request.getCustomer(), request,
                CouponStage.SERVICE, paymentRef, discount, request.getInitialPaymentAmount());
        if (usage != null && request.getCoupon() == null) {
            request.setCoupon(usage.getCoupon());
            requestRepository.save(request);
        }
    }

    /** إشعار العميل بإنشاء الطلب ونجاح الدفعة الأولية (مرة واحدة لكل طلب مهما تكرر callback/webhook). */
    private void notifyInitialPaymentCustomer(CarServiceRequest request) {
        if (request == null || request.getId() == null) {
            return;
        }
        notificationService.notifyRequestCustomer(request, NotificationTemplate.REQUEST_CREATED, null,
                "REQUEST_CREATED:" + request.getId());
        notificationService.notifyRequestCustomer(request, NotificationTemplate.PAYMENT_SUCCEEDED,
                Map.of("amount", String.valueOf(NotificationService.money(request.getInitialPaymentAmount()))),
                "PAYMENT_SUCCEEDED:INITIAL:" + request.getId());
    }

    /** إشعار العميل بنجاح دفعة (نهائية/قطع) مرة واحدة لكل محاولة دفع. */
    private void notifyPaymentSucceeded(CarServiceRequest request, PaymentIntent intent) {
        if (request == null || intent == null || intent.getId() == null) {
            return;
        }
        Double amount = intent.getInitialPaymentAmount() != null
                ? intent.getInitialPaymentAmount() : intent.getOriginalPrice();
        notificationService.notifyRequestCustomer(request, NotificationTemplate.PAYMENT_SUCCEEDED,
                Map.of("amount", String.valueOf(NotificationService.money(amount))),
                "PAYMENT_SUCCEEDED:INTENT:" + intent.getId());
        realtimeEvents.paymentStatusChanged(customerUserId(intent, request), intent.getId(), request.getId(),
                "PAID", intent.getInitialPaymentAmountHalalah());
    }

    /** إشعار العميل بفشل الدفع (مرة واحدة لكل محاولة). */
    private void notifyPaymentFailed(PaymentIntent intent) {
        if (intent == null || intent.getId() == null) {
            return;
        }
        CarServiceRequest request = getIntentRequest(intent);
        if (request != null) {
            notificationService.notifyRequestCustomer(request, NotificationTemplate.PAYMENT_FAILED, null,
                    "PAYMENT_FAILED:INTENT:" + intent.getId());
        }
        realtimeEvents.paymentStatusChanged(customerUserId(intent, request), intent.getId(),
                request == null ? null : request.getId(), "FAILED", intent.getInitialPaymentAmountHalalah());
    }

    private static Integer customerUserId(PaymentIntent intent, CarServiceRequest request) {
        if (request != null && request.getCustomer() != null && request.getCustomer().getUser() != null) {
            return request.getCustomer().getUser().getId();
        }
        return intent.getCustomer() != null && intent.getCustomer().getUser() != null
                ? intent.getCustomer().getUser().getId() : null;
    }

    private void assertRequestOwner(CarServiceRequest request, User user) {
        if (request.getCustomer() == null || user == null || user.getCustomer() == null
                || !request.getCustomer().getId().equals(user.getCustomer().getId())) {
            throw new ApiException("غير مصرح لك");
        }
    }

    private double couponValidationSubtotal(CarServiceRequest request, double grossAmount) {
        if (request.getOriginalPrice() != null) {
            return Math.max(0, request.getOriginalPrice()
                    - (request.getDiscount() == null ? 0 : request.getDiscount()));
        }
        if (request.getVatAmount() != null) {
            return Math.max(0, grossAmount - request.getVatAmount());
        }
        return grossAmount / 1.15;
    }

    // الرد على فاتورة الدفع للتقرير
    @Transactional
    public RequestResponseDto handleFinalInvoiceCallback(
            Map<String, Object> payload
    ) {
        if (payload == null
                || payload.get("id") == null
                || payload.get("status") == null) {
            throw new ApiException("Invalid invoice callback payload");
        }

        String invoiceId = payload.get("id").toString();
        String status = payload.get("status").toString();

        PaymentIntent found = paymentIntentRepository
                .findByInvoiceId(invoiceId)
                .orElseThrow(() ->
                        new ApiException("Payment intent not found"));

        if (found.getType() != PaymentIntentType.FINAL_PAYMENT) {
            throw new ApiException("This invoice is not a final payment");
        }

        if (!"paid".equalsIgnoreCase(status)) {
            // لا يُوثق بحالة الإشعار وحدها: تُقرأ حالة الفاتورة من Moyasar.
            // فشل/إلغاء/انتهاء مؤكد → المحاولة FAILED/EXPIRED والقطع تبقى غير مدفوعة.
            String gatewayStatus = fetchInvoiceStatus(invoiceId);
            if (!"paid".equalsIgnoreCase(gatewayStatus)) {
                if ("failed".equalsIgnoreCase(gatewayStatus) || "canceled".equalsIgnoreCase(gatewayStatus)
                        || "cancelled".equalsIgnoreCase(gatewayStatus)) {
                    partPaymentService.markIntentFailed(found.getId(), PaymentStatus.FAILED);
                    notifyPaymentFailed(found);
                } else if ("expired".equalsIgnoreCase(gatewayStatus)) {
                    partPaymentService.markIntentFailed(found.getId(), PaymentStatus.EXPIRED);
                }
                CarServiceRequest unpaidRequest = getIntentRequest(found);
                return unpaidRequest == null ? null : carServiceRequestService.toResponseDto(unpaidRequest);
            }
        }

        PaymentIntent intent = paymentIntentRepository.findByIdForUpdate(found.getId())
                .orElseThrow(() -> new ApiException("Payment intent not found"));

        validateIntentLinks(intent);

        CarServiceRequest request = intent.getReport() == null
                ? intent.getServiceRequest()
                : intent.getReport().getRequest();

        if (request == null) {
            throw new ApiException("Request not found");
        }

        // منع تكرار تنفيذ المعالجة عند تكرار callback
        if (intent.getPaymentStatus() == PaymentStatus.PAID) {
            return carServiceRequestService.toResponseDto(request);
        }

        InvoicePayment invoicePayment = resolveInvoicePayment(invoiceId, intent);
        String paymentId = invoicePayment.id();
        LocalDateTime invoicePaidAt = invoicePayment.paidAt();

        // دفعة بعد انتهاء المحاولة: لا تأكيد ولا كوبون؛ تُعلَّم للمراجعة ويُستلم الإشعار (لا إعادة محاولات من Moyasar)
        if (attemptExpired(intent, invoicePaidAt)) {
            partPaymentService.markPaidAfterExpiry(intent.getId(), paymentId);
            return carServiceRequestService.toResponseDto(request);
        }

        if (partPaymentService.isPartPayment(intent)) {
            finalizePartPayment(intent, request, paymentId);
            return carServiceRequestService.toResponseDto(request);
        }

        // ===== محاولة قديمة (قبل الدفع لكل قطعة): دفع كامل للتقرير كما كان =====
        RequestReport report = intent.getReport() != null
                ? intent.getReport()
                : getLatestReport(request.getId());
        RequestApproval approval = getApprovalForReport(report);

        if (approval.getApproved() != null) {
            throw new ApiException("تمت معالجة التقرير مسبقاً");
        }
        approval.setApproved(true);
        approval.setDecisionAt(TimeUtil.now());
        approvalRepo.save(approval);

        request.setFinalPaid(true);
        request.setFinalTransactionId(paymentId);
        request.setNextPaymentMethod(intent.getPaymentMethod());
        request.setNextPaymentStatus(PaymentStatus.PAID);
        request.setLastUpdated(TimeUtil.now());

        requestRepository.save(request);

        socketService.send(
                "/topic/current-orders/" + request.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(request)
        );

        socketService.send(
                "/topic/availability",
                appointmentService.getAllAvailability()
        );

        intent.setPaymentStatus(PaymentStatus.PAID);
        intent.setPaymentId(paymentId);
        intent.setPaidAt(TimeUtil.now());

        paymentIntentRepository.save(intent);

        socketService.send(
                "/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request)
        );

        if (request.getCurrentEmployee() != null) {
            notificationService.send(
                    request.getCurrentEmployee().getUser(),
                    NotificationType.PAYMENT_SUCCEEDED,
                    NotificationCategory.PAYMENT,
                    "تم سداد الدفعة النهائية",
                    "تم سداد الدفعة النهائية للطلب #"
                            + request.getOrderNumber(),
                    "Final payment completed",
                    "The final payment for request #" + request.getOrderNumber() + " has been completed.",
                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.REQUEST,
                    request.getId().toString(),
                    NotificationSection.REQUESTS,
                    "FINAL_PAID_STAFF:" + request.getId()
            );
        }

        return carServiceRequestService.toResponseDto(request);
    }

    /**
     * تأكيد سداد قطع (بعد تحقق المصدر الموثوق، والمحاولة مقفلة من المستدعي).
     * القطع تُعتمد مدفوعة مرة واحدة فقط؛ أي تكرار يُعلَّم DUPLICATE لاسترداده يدويًا.
     */
    private void finalizePartPayment(PaymentIntent intent, CarServiceRequest request, String paymentId) {
        CarServiceRequest locked = requestRepository.findByIdForUpdate(request.getId()).orElse(request);

        PartPaymentService.SettleResult result = partPaymentService.settle(intent, locked);

        intent.setPaymentStatus(PaymentStatus.PAID);
        intent.setPaymentId(paymentId);
        intent.setServiceRequest(null);
        intent.setPaidAt(TimeUtil.now());
        if (intent.getPricingMessage() != null
                && intent.getPricingMessage().startsWith(PartPaymentService.PAID_AFTER_EXPIRY)) {
            // عُلّمت سابقًا للمراجعة ثم ثبت نجاح الدفعة قبل الانتهاء: لا تبقى في قائمة الاسترداد
            log.warn("Payment intent {} accepted after review flag ({}); flag cleared",
                    intent.getId(), intent.getPricingMessage());
            intent.setPricingMessage(null);
        }
        if (result.duplicateParts() > 0) {
            intent.setPricingMessage("DUPLICATE_PARTS_REQUIRE_REFUND:" + result.duplicateParts());
            log.warn("Payment intent {} paid parts that were already paid ({} parts); manual refund needed",
                    intent.getId(), result.duplicateParts());
        }
        paymentIntentRepository.save(intent);

        // finalPaid = تم سداد دفعة قطع واحدة على الأقل (يمنع الإلغاء/الاسترداد كما كان)
        locked.setFinalPaid(true);
        if (paymentId != null) {
            locked.setFinalTransactionId(paymentId);
        }
        locked.setNextPaymentMethod(intent.getPaymentMethod());
        locked.setNextPaymentStatus(PaymentStatus.PAID);
        if (locked.getCustomer() != null && locked.getCustomer().getUser() != null
                && locked.getCustomer().getUser().getTestTechnician() != null
                && intent.getPaymentMethod() != PaymentMethod.WALLET) {
            locked.setAssignedTechnician(locked.getCustomer().getUser().getTestTechnician());
        }
        locked.setLastUpdated(TimeUtil.now());
        requestRepository.save(locked);

        // تسجيل استخدام كوبون دفعة التقرير بعد نجاح الدفع فقط، مرة واحدة لكل محاولة دفع
        couponService.recordPaidUsage(intent.getCouponCode(), locked.getCustomer(), locked,
                CouponStage.REPORT, "INTENT:" + intent.getId(),
                intent.getDiscount(), intent.getInitialPaymentAmount());

        if (locked.getCustomer() != null && locked.getCustomer().getUser() != null) {
            socketService.send(
                    "/topic/current-orders/" + locked.getCustomer().getUser().getId(),
                    carServiceRequestService.toCurrentDto(locked)
            );
        }
        socketService.send("/topic/availability", appointmentService.getAllAvailability());
        socketService.send(
                "/topic/employee-request-details/" + locked.getId(),
                requestMapper.toEmployeeDetailsDto(locked)
        );

        Employee technician = locked.getCurrentEmployee() != null
                ? locked.getCurrentEmployee() : locked.getAssignedTechnician();
        if (technician != null && technician.getUser() != null) {
            notificationService.send(
                    technician.getUser(),
                    NotificationType.PAYMENT_SUCCEEDED,
                    NotificationCategory.PAYMENT,
                    "تم سداد قطع معتمدة",
                    "سدّد العميل " + result.paidParts() + " قطعة معتمدة للطلب #"
                            + locked.getOrderNumber() + ". راجع القطع المدفوعة قبل الإصلاح.",
                    "Approved parts paid",
                    "The customer paid " + result.paidParts() + " approved part(s) for request #" + locked.getOrderNumber() + ". Review the paid parts before the repair.",
                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.REQUEST,
                    locked.getId().toString(),
                    NotificationSection.REQUESTS,
                    "PARTS_PAID_STAFF:" + intent.getId()
            );
        }
        notifyPaymentSucceeded(locked, intent);
    }

    /** إلغاء محاولة دفع قطع قائمة من العميل (لا يمس محاولة مدفوعة أو فاتورة مدفوعة لدى Moyasar). */
    @Transactional
    public void cancelFinalPayment(Integer paymentIntentId, HttpServletRequest httpRequest) {
        User user = authService.getAuthenticatedUser(httpRequest);
        PaymentIntent intent = paymentIntentRepository.findById(paymentIntentId)
                .orElseThrow(() -> new ApiException("Payment attempt not found"));
        if (intent.getType() != PaymentIntentType.FINAL_PAYMENT) {
            throw new ApiException("Not a final payment");
        }
        validateIntentOwner(intent, user);
        if (intent.getPaymentStatus() == PaymentStatus.PAID) {
            throw new ApiException("تم السداد مسبقاً؛ لا يمكن الإلغاء");
        }
        if (intent.getInvoiceId() != null && "paid".equalsIgnoreCase(fetchInvoiceStatus(intent.getInvoiceId()))) {
            throw new ApiException("تم الدفع لدى مزود الدفع وسيُؤكَّد تلقائيًا");
        }
        partPaymentService.markIntentFailed(intent.getId(), PaymentStatus.FAILED);
    }

    private String fetchInvoiceStatus(String invoiceId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");
        ResponseEntity<Map> response = restTemplate.exchange(
                "https://api.moyasar.com/v1/invoices/" + invoiceId,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );
        Map data = response.getBody();
        return data == null ? null : String.valueOf(data.get("status"));
    }

    // إكمال الدفع سواء كان لإنشاء طلب أو للدفعة النهائية
    /** صلاحية محاولة الدفع بالدقائق (قرار تجاري: 10 دقائق تكفي تحقق 3DS في Moyasar SDK). */
    public static final int ATTEMPT_VALIDITY_MINUTES = 10;

    static final String ATTEMPT_EXPIRED = "انتهت صلاحية عملية الدفع، يرجى إنشاء عملية دفع جديدة";

    /** المحاولة منتهية: عُلّمت EXPIRED أو تجاوزت وقت انتهائها دون أن تُدفع (بتوقيت الرياض كما أُنشئت). */
    static boolean attemptExpired(PaymentIntent intent) {
        return attemptExpired(intent, null);
    }

    /**
     * الحكم بوقت نجاح الدفعة الفعلي لدى Moyasar (paidAt) لا بوقت وصول الإشعار:
     * دفعة نجحت قبل انتهاء المحاولة تُقبل حتى لو وصل webhook/confirm بعد المهلة، أو كانت المحاولة
     * عُلّمت EXPIRED محليًا (عند فتح صفحة الدفع من جديد). دفعة نجحت بعد الانتهاء تُرفض.
     * paidAt غير معروف (null) = السلوك الأحوط: وقت الوصول وحالة EXPIRED.
     */
    static boolean attemptExpired(PaymentIntent intent, LocalDateTime paidAt) {
        if (intent == null || intent.getPaymentStatus() == PaymentStatus.PAID) {
            return false;
        }
        // محاولة أولية عُلّمت EXPIRED نهائية: لا تُعلَّم كذلك إلا بعد رفض دفعة متأخرة (للمراجعة/الاسترداد)
        // أو بانتهاء فاتورتها لدى Moyasar؛ فلا تُقبل لاحقًا (لا طلب بعد احتمال بدء الاسترداد).
        // أما دفع القطع فقد يُعلَّم EXPIRED بمجرد فتح صفحة الدفع من جديد، فيُحكم فيه بوقت الدفع.
        if (intent.getPaymentStatus() == PaymentStatus.EXPIRED
                && intent.getType() != PaymentIntentType.FINAL_PAYMENT) {
            return true;
        }
        if (paidAt != null && intent.getExpiresAt() != null) {
            return paidAt.isAfter(intent.getExpiresAt());
        }
        return intent.getPaymentStatus() == PaymentStatus.EXPIRED
                || (intent.getExpiresAt() != null && intent.getExpiresAt().isBefore(TimeUtil.now()));
    }

    private static final java.time.ZoneId RIYADH = java.time.ZoneId.of("Asia/Riyadh");

    /**
     * وقت نجاح الدفعة من كائن Payment المجلوب من Moyasar (لا من جسم الإشعار).
     * Moyasar لا يوفر paid_at؛ updated_at = آخر تحديث للدفعة، وللدفعة بحالة paid هو وقت انتقالها إلى paid
     * (أي تحديث لاحق يجعله أحدث فقط: أي يميل للرفض لا للقبول). يُحوَّل إلى توقيت الرياض كوقت انتهاء المحاولة.
     * لا قيمة أو صيغة غير مفهومة = null.
     */
    static LocalDateTime moyasarPaidAt(Map<?, ?> payment) {
        return moyasarPaidAt(payment, null);
    }

    /**
     * أدق حد أعلى لوقت النجاح: الأقدم بين updated_at للدفعة و created_at لغلاف إشعار payment_paid
     * (كلاهما لا يسبق النجاح الفعلي، فالأقدم لا يقبل دفعة متأخرة أبدًا، ويحمي من تحرّك updated_at لاحقًا).
     * وقت الغلاف يُتجاهل إن سبق created_at للدفعة (غير منطقي: حماية من وقت مزوّر).
     */
    static LocalDateTime moyasarPaidAt(Map<?, ?> payment, LocalDateTime eventCreatedAt) {
        LocalDateTime updated = payment == null ? null : moyasarTime(payment.get("updated_at"));
        LocalDateTime created = payment == null ? null : moyasarTime(payment.get("created_at"));
        LocalDateTime event = eventCreatedAt != null && created != null && !eventCreatedAt.isBefore(created)
                ? eventCreatedAt : null;
        if (updated == null) {
            return event;
        }
        return event != null && event.isBefore(updated) ? event : updated;
    }

    /** وقت Moyasar (ISO-8601 بمنطقة زمنية، مثل 2026-12-12T07:05:00.000Z) بتوقيت الرياض؛ غير ذلك = null. */
    static LocalDateTime moyasarTime(Object raw) {
        if (raw == null || String.valueOf(raw).isBlank()) {
            return null;
        }
        String value = String.valueOf(raw).trim();
        try {
            return java.time.OffsetDateTime.parse(value).atZoneSameInstant(RIYADH).toLocalDateTime();
        } catch (java.time.format.DateTimeParseException e) {
            try {
                return java.time.Instant.parse(value).atZone(RIYADH).toLocalDateTime();
            } catch (java.time.format.DateTimeParseException ignored) {
                log.warn("Unrecognized Moyasar timestamp: {}", value);
                return null;
            }
        }
    }

    /**
     * قرار تجاري: لا تُكمَل محاولة منتهية، والعميل ينشئ محاولة جديدة (يُعاد فيها حساب المبلغ والكوبون).
     * verifiedPaymentId = دفعة مؤكَّدة النجاح من Moyasar: تُحفظ للمراجعة/الاسترداد دون تأكيد الطلب.
     */
    private void rejectIfExpired(PaymentIntent intent, String verifiedPaymentId, LocalDateTime paidAt) {
        if (attemptExpired(intent, paidAt)) {
            partPaymentService.markPaidAfterExpiry(intent.getId(), verifiedPaymentId);
            throw new ApiException(ATTEMPT_EXPIRED);
        }
    }

    private RequestResponseDto completePayment(
            PaymentIntent intent,
            String paymentId,
            LocalDateTime paidAt
    ) {
        intent = paymentIntentRepository
                .findByIdForUpdate(intent.getId())
                .orElseThrow(() ->
                        new ApiException("PaymentIntent not found"));

        validateIntentLinks(intent);

        // محاولة منتهية لا تُكمَل (SDK و webhook والفواتير)؛ المدفوعة سابقًا تمر لمسار عدم التكرار
        rejectIfExpired(intent, paymentId, paidAt);

        // دفع قطع: سداد مؤكَّد من Moyasar يُقبل حتى لو عُلّمت المحاولة فاشلة محليًا (المال وصل فعلًا)؛
        // وتكرار القطع المدفوعة يُعالج في settle.
        boolean partPayment = intent.getType() == PaymentIntentType.FINAL_PAYMENT
                && partPaymentService.isPartPayment(intent);
        if (partPayment && intent.getPaymentStatus() != PaymentStatus.PAID
                && intent.getPaymentStatus() != PaymentStatus.REFUNDED) {
            CarServiceRequest partRequest = getIntentRequest(intent);
            if (partRequest == null) {
                throw new ApiException("Payment intent type or request is invalid");
            }
            finalizePartPayment(intent, partRequest, paymentId);
            return carServiceRequestService.toResponseDto(partRequest);
        }

        if (intent.getPaymentStatus() != PaymentStatus.INITIATED) {
            if (intent.getPaymentStatus() == PaymentStatus.PAID
                    && intent.getPaymentId() != null
                    && intent.getPaymentId().equals(paymentId)
                    && getIntentRequest(intent) != null) {
                return carServiceRequestService.toResponseDto(
                        getIntentRequest(intent)
                );
            }

            throw new ApiException("Payment is not valid for completion");
        }

        CarServiceRequest request = intent.getType() == PaymentIntentType.FINAL_PAYMENT
                && intent.getReport() != null
                ? intent.getReport().getRequest()
                : intent.getServiceRequest();

        // الدفع لإنشاء طلب جديد
        if (intent.getType() == PaymentIntentType.REQUEST
                && request == null) {

            request = createRequestFromIntent(intent);

            request.setInitialTransactionId(paymentId);
            request.setPaymentId(paymentId);

            requestRepository.save(request);

            intent.setServiceRequest(request);

        } else {
            // الدفع النهائي لطلب موجود
            if (request == null
                    || intent.getType() != PaymentIntentType.FINAL_PAYMENT) {
                throw new ApiException("Payment intent type or request is invalid");
            }

            RequestReport report = intent.getReport() != null
                    ? intent.getReport()
                    : getLatestReport(request.getId());
            RequestApproval approval = getApprovalForReport(report);

            if (approval.getApproved() != null
                    || paymentIntentRepository.existsByReport_IdAndTypeAndPaymentStatus(
                    report.getId(), PaymentIntentType.FINAL_PAYMENT, PaymentStatus.PAID)) {
                throw new ApiException("Final payment already completed");
            }

            intent.setReport(report);
            approval.setApproved(true);
            approval.setDecisionAt(TimeUtil.now());
            approvalRepo.save(approval);

            request.setFinalPaid(true);
            request.setFinalTransactionId(paymentId);
            request.setNextPaymentMethod(intent.getPaymentMethod());
            request.setNextPaymentStatus(PaymentStatus.PAID);

            User customerUser = request.getCustomer().getUser();

            if (customerUser.getTestTechnician() != null) {
                request.setAssignedTechnician(
                        customerUser.getTestTechnician()
                );
            }

            request.setLastUpdated(TimeUtil.now());

            requestRepository.save(request);

            // تسجيل استخدام الكوبون إن وجد
            if (intent.getCouponCode() != null
                    && !intent.getCouponCode().isBlank()) {

                couponService.recordPaidUsage(intent.getCouponCode(), request.getCustomer(), request,
                        CouponStage.REPORT, "INTENT:" + intent.getId(),
                        intent.getDiscount(), intent.getInitialPaymentAmount());
            }

            socketService.send(
                    "/topic/current-orders/"
                            + request.getCustomer().getUser().getId(),
                    carServiceRequestService.toCurrentDto(request)
            );

            socketService.send(
                    "/topic/request/" + request.getId(),
                    carServiceRequestService.toDetailsDto(request)
            );

            socketService.send(
                    "/topic/availability",
                    appointmentService.getAllAvailability()
            );

            if (request.getCurrentEmployee() != null) {
                notificationService.send(
                        request.getCurrentEmployee().getUser(),
                        NotificationType.PAYMENT_SUCCEEDED,
                        NotificationCategory.PAYMENT,
                        "تم سداد الدفعة النهائية",
                        "تم سداد الدفعة النهائية للطلب #"
                                + request.getOrderNumber(),
                        "Final payment completed",
                        "The final payment for request #" + request.getOrderNumber() + " has been completed.",
                        NotificationActionType.OPEN_ENTITY,
                        NotificationEntityType.REQUEST,
                        request.getId().toString(),
                        NotificationSection.REQUESTS,
                        "FINAL_PAID_STAFF:" + request.getId()
                );
            }

            notifyPaymentSucceeded(request, intent);
        }

        intent.setPaymentStatus(PaymentStatus.PAID);
        intent.setPaymentId(paymentId);
        if (intent.getType() == PaymentIntentType.REQUEST) {
            intent.setServiceRequest(request);
        } else {
            intent.setServiceRequest(null);
        }
        intent.setPaidAt(TimeUtil.now());

        paymentIntentRepository.save(intent);

        socketService.send(
                "/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request)
        );

        return carServiceRequestService.toResponseDto(request);
    }

    // إنشاء محاولة دفع داخل التطبيق لطلب جديد
    @Transactional
    public MobilePaymentResponse prepareMobilePayment(
            HttpServletRequest request,
            CreateRequestStepDto dto
    ) {
        User user = authService.getAuthenticatedUser(request);

        // كوبون يغطي الدفعة الأولية كاملة (أو إعادة إرسال طلب تأكد به): تأكيد مباشر دون Moyasar ودون محفظة
        CarServiceRequest byCoupon = couponConfirmedResend(user, dto);
        CarServiceRequest draft = byCoupon != null ? null
                : carServiceRequestService.buildValidatedRequest(user, dto);
        if (byCoupon == null) {
            byCoupon = confirmIfCouponCoversInitial(user, dto, draft);
        }
        if (byCoupon != null) {
            // نفس شكل الاستجابة: لا محاولة دفع ولا givenId، المبلغ 0 والحالة PAID والطريقة COUPON في payment
            MobilePaymentResponse covered = new MobilePaymentResponse(byCoupon.getId(), null, null, 0, "SAR",
                    "Payment for order #" + byCoupon.getId(), PaymentStatus.PAID.name());
            covered.setPayment(couponInitialSummary(byCoupon, dto.getCouponCode()));
            return covered;
        }

        PaymentIntent intent = new PaymentIntent();

        intent.setCustomer(user.getCustomer());
        intent.setCar(draft.getCar());
        intent.setServiceOption(draft.getServiceOption());
        intent.setProblemDescription(draft.getProblemDescription());
        intent.setAppointmentDate(draft.getAppointmentDate());
        intent.setAppointmentTime(draft.getAppointmentTime());
        intent.setHydraulicTruck(draft.isHydraulicTruck());
        intent.setLocation(draft.getLocation());
        intent.setType(PaymentIntentType.REQUEST);

        intent.setPaymentMethod(draft.getPaymentMethod());
        intent.setEstimatedPrice(draft.getEstimatedPrice());
        intent.setOriginalPrice(draft.getOriginalPrice());
        intent.setDiscount(draft.getDiscount());
        intent.setVatAmount(draft.getVatAmount());
        intent.setCouponValid(draft.getCouponValid());
        intent.setPricingMessage(draft.getPricingMessage());
        // حفظ الكوبون على المحاولة (كان مفقودًا هنا: الخصم يُطبَّق دون تسجيل الاستخدام بعد الدفع،
        // فيُعاد استخدام كوبون المرة الواحدة). التسجيل نفسه بعد تأكيد الدفع فقط في createRequestFromIntent.
        if (Boolean.TRUE.equals(draft.getCouponValid()) && dto.getCouponCode() != null
                && !dto.getCouponCode().isBlank()) {
            intent.setCouponCode(dto.getCouponCode().trim().toUpperCase());
        }

        if (draft.getEstimatedPrice() == null || draft.getEstimatedPrice() <= 0) {
            throw new ApiException("لا يوجد مبلغ للدفع");
        }
        intent.setInitialPaymentAmount(draft.getEstimatedPrice());
        intent.setInitialPaymentAmountHalalah(
                (int) Math.round(draft.getEstimatedPrice() * 100)
        );
        intent.setInitialPaymentMethod(draft.getPaymentMethod());
        intent.setPaymentStatus(PaymentStatus.INITIATED);
        intent.setCreatedAt(TimeUtil.now());
        intent.setExpiresAt(TimeUtil.now().plusMinutes(ATTEMPT_VALIDITY_MINUTES));

        String givenId = UUID.randomUUID().toString();
        intent.setGivenId(givenId);

        paymentIntentRepository.save(intent);

        log.info(
                "Prepared mobile payment {}, givenId={}",
                intent.getId(),
                intent.getGivenId()
        );

        int amountHalalah =
                (int) Math.round(intent.getEstimatedPrice() * 100);

        MobilePaymentResponse prepared = new MobilePaymentResponse(
                intent.getId(),
                intent.getId(),
                givenId,
                amountHalalah,
                "SAR",
                "Payment for order #" + intent.getId(),
                "PREPARED"
        );
        PaymentSummaryDto summary = PaymentSummaryDto.of(intent, PaymentSummaryDto.METHOD_MOYASAR, "INITIAL");
        summary.setStatus("PREPARED");
        prepared.setPayment(summary);
        return prepared;
    }

    // تأكيد الدفع داخل التطبيق
    @Transactional
    public ConfirmMobilePaymentResponse confirmMobilePayment(
            ConfirmMobilePaymentRequest dto,
            HttpServletRequest httpRequest
    ) {
        User user = authService.getAuthenticatedUser(httpRequest);
        PaymentIntent intent = paymentIntentRepository
                .findById(dto.getPaymentAttemptId())
                .orElseThrow(() ->
                        new ApiException("Payment attempt not found"));

        if (intent.getType() != PaymentIntentType.REQUEST) {
            throw new ApiException("Not a request payment");
        }
        validateIntentOwner(intent, user);

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");

        ResponseEntity<Map> response = restTemplate.exchange(
                "https://api.moyasar.com/v1/payments/" + dto.getPaymentId(),
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );

        Map<String, Object> payment = response.getBody();
        log.info("Moyasar payment fetched: id={}, status={}",
                payment != null ? payment.get("id") : null,
                payment != null ? payment.get("status") : null);

        if (payment == null) {
            throw new ApiException("Payment not found");
        }

        String status = payment.get("status").toString();

        if (!"paid".equalsIgnoreCase(status)) {
            throw new ApiException("Payment not completed");
        }

        Integer amount = ((Number) payment.get("amount")).intValue();

        if (!amount.equals(intent.getInitialPaymentAmountHalalah())) {
            throw new ApiException("Amount mismatch");
        }

        if (!"SAR".equals(payment.get("currency").toString())) {
            throw new ApiException("Currency mismatch");
        }

        Object metaObj = payment.get("metadata");

        if (!(metaObj instanceof Map<?, ?> metadata)) {
            throw new ApiException("Metadata missing");
        }

        if (metadata.get("givenId") == null
                || !intent.getGivenId().equals(metadata.get("givenId").toString())) {
            throw new ApiException("GivenId mismatch");
        }

        RequestResponseDto request =
                completePayment(intent, dto.getPaymentId(), moyasarPaidAt(payment));

        CarServiceRequest serviceRequest = requestRepository
                .findById(request.getId())
                .orElseThrow(() ->
                        new ApiException("Request not found"));

        String carInfo =
                formatArabicPlate(serviceRequest.getCar().getPlateNumberArabic())
                        + "\n"
                        + formatEnglishPlate(
                        serviceRequest.getCar().getPlateNumberEnglish()
                );

        String appointmentDate = serviceRequest.getAppointmentDate()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));

        ConfirmMobilePaymentResponse confirmed = new ConfirmMobilePaymentResponse(
                request.getId(),
                request.getOrderNumber(),
                intent.getId(),
                request.getStatus(),
                serviceRequest.getServiceOption().getDisplayName(),
                serviceRequest.getLocation().getAddress(),
                appointmentDate,
                carInfo,
                formatArabicPlate(
                        serviceRequest.getCar().getPlateNumberArabic()
                ),
                formatEnglishPlate(
                        serviceRequest.getCar().getPlateNumberEnglish()
                ),
                serviceRequest.getEstimatedPrice(),
                intent.getId(),
                dto.getPaymentId(),
                PaymentStatus.PAID.name()
        );
        // ملخص الدفع الموحد: المبلغ الأصلي والخصم والنهائي والمرجع بعد التأكيد
        PaymentIntent paid = paymentIntentRepository.findById(intent.getId()).orElse(intent);
        confirmed.setPayment(PaymentSummaryDto.of(paid, PaymentSummaryDto.METHOD_MOYASAR, "INITIAL"));
        return confirmed;
    }

    // Webhook
    @Transactional
    public void handleWebhook(
            String token,
            String body
    ) {
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception e) {
            throw new ApiException("Webhook payment validation failed");
        }
        // شكل Moyasar الرسمي: {id, type, secret_token, data:{payment}}؛ والشكل السابق (الدفعة في الجذر + ترويسة) ما زال مقبولًا
        String secret = token != null && !token.isBlank() ? token : root.path("secret_token").asText(null);
        if (secret == null || !webhookToken.equals(secret)) {
            throw new ApiException("Invalid webhook token");
        }
        String eventType = root.path("type").asText("");
        if ("webhook_verification".equals(eventType)) {
            // يصل بعد التحقق من secret_token أعلاه؛ لا يمس أي دفعة أو بيانات
            verifyMoyasarWebhook(root.path("data"));
            return;
        }
        if (!eventType.isEmpty() && !eventType.startsWith("payment_")) {
            // أحداث غير الدفع الأخرى تُستلم دون معالجة
            log.info("Moyasar webhook event ignored: {}", eventType);
            return;
        }

        try {
            log.info("Moyasar webhook received: type={}", eventType);

            JsonNode data = root.hasNonNull("data") ? root.path("data") : root;

            String paymentId = data.path("id").asText();
            String status = data.path("status").asText();
            Integer amount = data.path("amount").asInt();
            String currency = data.path("currency").asText();
            String givenId = data.path("metadata").path("givenId").asText();

            PaymentIntent intent = paymentIntentRepository
                    .findByGivenId(givenId)
                    .orElseThrow(() ->
                            new ApiException("PaymentIntent not found"));

            if (paymentId.isBlank() || givenId.isBlank()) {
                throw new ApiException("Invalid webhook payment details");
            }

            if (intent.getPaymentStatus() == PaymentStatus.PAID) {
                return;
            }

            // شحن المحفظة عبر webhook (لم يكن مدعومًا: نوعه كان فارغًا فيفشل الإكمال)
            if (WalletService.isTopup(intent)) {
                handleTopupWebhook(intent, paymentId, status, amount, currency);
                return;
            }

            validateIntentLinks(intent);

            if (!"paid".equalsIgnoreCase(status)) {
                // فشل مؤكد: المحاولة FAILED (لا طلب، ولا استخدام كوبون، ولا خصم). يُرد 200 فلا يعيد Moyasar الإرسال
                if ("failed".equalsIgnoreCase(status) && "failed".equalsIgnoreCase(fetchPaymentStatus(paymentId))) {
                    partPaymentService.markIntentFailed(intent.getId(), PaymentStatus.FAILED);
                    notifyPaymentFailed(intent);
                }
                log.info("Webhook for intent {} with non-paid status {}", intent.getId(), status);
                return;
            }

            if (!"SAR".equals(currency)) {
                throw new ApiException("Currency mismatch");
            }

            if (!amount.equals(intent.getInitialPaymentAmountHalalah())) {
                throw new ApiException("Amount mismatch");
            }

            validateIntentLinks(intent);
            // وقت إنشاء إشعار payment_paid (بعد التحقق من secret_token) حد إضافي لوقت النجاح
            LocalDateTime eventCreatedAt = "payment_paid".equals(eventType) && root.hasNonNull("data")
                    ? moyasarTime(root.path("created_at").asText(null)) : null;
            LocalDateTime paidAt = verifyMoyasarPayment(paymentId, intent, eventCreatedAt);

            // دفعة نجحت بعد انتهاء المحاولة: لا تُكمَل؛ تُعلَّم للمراجعة ويُستلم الإشعار
            // (لا خطأ حتى لا يعيد Moyasar الإرسال)، والعميل ينشئ محاولة جديدة.
            // دفعة نجحت قبل الانتهاء تُكمَل ولو وصل الإشعار متأخرًا.
            if (attemptExpired(intent, paidAt)) {
                partPaymentService.markPaidAfterExpiry(intent.getId(), paymentId);
                return;
            }

            completePayment(intent, paymentId, paidAt);

            intent.setPaymentId(paymentId);
            paymentIntentRepository.save(intent);

            log.info(
                    "Payment {} confirmed for intent {}",
                    paymentId,
                    intent.getId()
            );

        } catch (Exception e) {
            log.error("Webhook Error", e);
            if (e instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException("Webhook payment validation failed");
        }
    }

    /** webhook لشحن المحفظة: تحقق من Moyasar ثم إيداع مرة واحدة (مقفل وبمرجع TOPUP:{id}). */
    private void handleTopupWebhook(PaymentIntent intent, String paymentId, String status,
                                    Integer amount, String currency) {
        if (!"paid".equalsIgnoreCase(status)) {
            if ("failed".equalsIgnoreCase(status) && "failed".equalsIgnoreCase(fetchPaymentStatus(paymentId))) {
                partPaymentService.markIntentFailed(intent.getId(), PaymentStatus.FAILED);
            }
            return;
        }
        if (!"SAR".equals(currency) || amount == null || !amount.equals(intent.getInitialPaymentAmountHalalah())) {
            throw new ApiException("Amount mismatch");
        }
        verifyMoyasarPayment(paymentId, intent);
        PaymentIntent locked = paymentIntentRepository.findByIdForUpdate(intent.getId())
                .orElseThrow(() -> new ApiException("Payment intent not found"));
        walletService.completeTopup(locked, paymentId, amount);
    }

    private static final java.util.regex.Pattern WEBHOOK_ID =
            java.util.regex.Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final java.util.regex.Pattern VERIFICATION_CODE = java.util.regex.Pattern.compile("\\d{4,10}");

    /**
     * يؤكد الـwebhook لدى Moyasar: POST /v1/webhooks/{webhook_id}/verify بالجسم {"code": verification_code}
     * وبمفتاح MOYASAR_SECRET_KEY. لا يُعتبر ناجحًا إلا إذا ردّ Moyasar بـ verified=true.
     * الحدث لا يُعاد إرساله، لذا لا يُرمى خطأ (يُرد 200) ويُسجَّل سبب الفشل فقط دون الرمز أو الأسرار؛
     * عند الفشل يُطلب رمز جديد من لوحة Moyasar (Resend code).
     */
    private void verifyMoyasarWebhook(JsonNode data) {
        String webhookId = data.path("webhook_id").asText("");
        String code = data.path("verification_code").asText("");
        if (!WEBHOOK_ID.matcher(webhookId).matches() || !VERIFICATION_CODE.matcher(code).matches()) {
            log.warn("Moyasar webhook verification skipped: missing or malformed webhook_id/verification_code");
            return;
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setBasicAuth(secretKey, "");
            headers.setContentType(MediaType.APPLICATION_JSON);
            ResponseEntity<Map> response = restTemplate.exchange(
                    "https://api.moyasar.com/v1/webhooks/" + webhookId + "/verify",
                    HttpMethod.POST,
                    new HttpEntity<>(Map.of("code", code), headers),
                    Map.class
            );
            Map<?, ?> body = response.getBody();
            if (response.getStatusCode().is2xxSuccessful() && body != null
                    && Boolean.TRUE.equals(body.get("verified"))
                    && webhookId.equalsIgnoreCase(String.valueOf(body.get("id")))) {
                log.info("Moyasar webhook {} verified", webhookId);
            } else {
                log.warn("Moyasar webhook {} verification not confirmed (status {})",
                        webhookId, response.getStatusCode().value());
            }
        } catch (org.springframework.web.client.HttpStatusCodeException e) {
            // نوع الخطأ فقط (مثل webhook_verification_invalid/expired/locked)، دون جسم الرد كاملًا
            String type = null;
            try {
                type = objectMapper.readTree(e.getResponseBodyAsString()).path("type").asText(null);
            } catch (Exception ignored) {
                // جسم غير JSON
            }
            log.warn("Moyasar webhook {} verification rejected: status {} type {}",
                    webhookId, e.getStatusCode().value(), type);
        } catch (RuntimeException e) {
            log.warn("Moyasar webhook {} verification failed: {}", webhookId, e.getClass().getSimpleName());
        }
    }

    /** حالة الدفع لدى Moyasar (لا يُوثق بحالة الإشعار وحدها). */
    private String fetchPaymentStatus(String paymentId) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setBasicAuth(secretKey, "");
            ResponseEntity<Map> response = restTemplate.exchange(
                    "https://api.moyasar.com/v1/payments/" + paymentId,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    Map.class
            );
            Map<?, ?> data = response.getBody();
            return data == null ? null : String.valueOf(data.get("status"));
        } catch (RuntimeException e) {
            log.warn("Could not read Moyasar payment {}", paymentId, e);
            return null;
        }
    }

    // إنشاء طلب من PaymentIntent بعد نجاح الدفع داخل التطبيق
    // ===================== كوبون يغطي 100% من الدفعة الأولية =====================

    static final String COUPON_PAYMENT_PREFIX = "COUPON:REQ:";

    /** كوبون صالح يغطي الدفعة الأولية كاملة: السعر الأصلي > 0 والنهائي بعد الخصم = 0 (يحسبه الخادم). */
    static boolean couponCoversInitial(CarServiceRequest draft, String couponCode) {
        return draft != null && couponCode != null && !couponCode.isBlank()
                && Boolean.TRUE.equals(draft.getCouponValid())
                && draft.getOriginalPrice() != null && draft.getOriginalPrice() > 0
                && draft.getEstimatedPrice() != null && draft.getEstimatedPrice() <= 0;
    }

    /**
     * إعادة إرسال طلب سبق تأكيده بكوبون 100% (نفس العميل والسيارة والموعد والكوبون):
     * يُعاد الطلب نفسه دون تأكيد ثانٍ ودون تسجيل الكوبون مرة أخرى.
     */
    private CarServiceRequest couponConfirmedResend(User user, CreateRequestStepDto dto) {
        if (user == null || user.getCustomer() == null || dto == null || dto.getCouponCode() == null
                || dto.getCouponCode().isBlank() || dto.getCarId() == null
                || dto.getAppointmentDate() == null || dto.getAppointmentTime() == null) {
            return null;
        }
        String code = dto.getCouponCode().trim();
        return requestRepository
                .findFirstByCustomer_IdAndCar_IdAndAppointmentDateAndAppointmentTimeAndInitialTransactionIdStartingWithOrderByIdDesc(
                        user.getCustomer().getId(), dto.getCarId(), dto.getAppointmentDate(),
                        dto.getAppointmentTime(), COUPON_PAYMENT_PREFIX)
                .filter(existing -> existing.getCoupon() != null
                        && code.equalsIgnoreCase(existing.getCoupon().getCode()))
                .orElse(null);
    }

    /**
     * قرار تجاري: كوبون يغطي 100% من الدفعة الأولية → يتأكد الطلب مباشرة (PAID، المبلغ 0، الطريقة COUPON)
     * دون Moyasar ودون محفظة ودون محاولة دفع. استخدام الكوبون يُسجَّل بعد إنشاء الطلب في نفس المعاملة
     * (فشل التسجيل يلغي الطلب). null = الكوبون لا يغطي المبلغ كاملًا فيكمل المسار العادي.
     */
    private CarServiceRequest confirmIfCouponCoversInitial(User user, CreateRequestStepDto dto, CarServiceRequest draft) {
        if (!couponCoversInitial(draft, dto.getCouponCode())) {
            return null;
        }
        // ناقل بيانات فقط (لا يُحفظ): لا محاولة دفع بمبلغ صفر
        PaymentIntent snapshot = new PaymentIntent();
        snapshot.setType(PaymentIntentType.REQUEST);
        snapshot.setCustomer(user.getCustomer());
        snapshot.setCar(draft.getCar());
        snapshot.setServiceOption(draft.getServiceOption());
        snapshot.setProblemDescription(draft.getProblemDescription());
        snapshot.setAppointmentDate(draft.getAppointmentDate());
        snapshot.setAppointmentTime(draft.getAppointmentTime());
        snapshot.setHydraulicTruck(draft.isHydraulicTruck());
        snapshot.setLocation(draft.getLocation());
        // طريقة الدفع COUPON في الطلب (paymentMethod و initialPaymentMethod) — تتطلب سكربت 08
        snapshot.setPaymentMethod(PaymentMethod.COUPON);
        snapshot.setEstimatedPrice(0.0);
        snapshot.setOriginalPrice(draft.getOriginalPrice());
        snapshot.setDiscount(draft.getDiscount());
        snapshot.setVatAmount(draft.getVatAmount());
        snapshot.setCouponValid(true);
        snapshot.setPricingMessage(draft.getPricingMessage());
        snapshot.setCouponCode(dto.getCouponCode().trim().toUpperCase());
        snapshot.setInitialPaymentAmount(0.0);
        snapshot.setInitialPaymentAmountHalalah(0);

        CarServiceRequest created = createRequestFromIntent(snapshot, null);
        String reference = COUPON_PAYMENT_PREFIX + created.getId();
        created.setInitialTransactionId(reference);
        created.setPaymentId(reference);
        created.setRemainingAmount(0.0);
        requestRepository.save(created);
        log.info("Initial payment covered by coupon {} for request {}", snapshot.getCouponCode(), created.getId());
        return created;
    }

    /** طلب تأكدت دفعته الأولية بكوبون 100% (لم يُدفع أي مبلغ). */
    public static boolean isCoveredByCoupon(CarServiceRequest request) {
        return request != null && request.getInitialTransactionId() != null
                && request.getInitialTransactionId().startsWith(COUPON_PAYMENT_PREFIX)
                && (request.getInitialPaymentAmountHalalah() == null || request.getInitialPaymentAmountHalalah() == 0);
    }

    /** ملخص الدفع الموحد لطلب تأكد بكوبون 100%: المبلغ 0، الحالة PAID، الطريقة COUPON. */
    private PaymentSummaryDto couponInitialSummary(CarServiceRequest request, String couponCode) {
        PaymentSummaryDto summary = new PaymentSummaryDto();
        summary.setMethod(PaymentSummaryDto.METHOD_COUPON);
        summary.setStage("INITIAL");
        summary.setRequestId(request.getId());
        summary.setOriginalAmount(request.getOriginalPrice());
        summary.setDiscountAmount(request.getDiscount());
        summary.setFinalAmount(0.0);
        summary.setFinalAmountHalalah(0);
        summary.setCouponCode(couponCode == null ? null : couponCode.trim().toUpperCase());
        summary.setStatus(PaymentStatus.PAID.name());
        summary.setPaymentReference(request.getInitialTransactionId());
        return summary;
    }

    private CarServiceRequest createRequestFromIntent(
            PaymentIntent intent
    ) {
        return createRequestFromIntent(intent, "INTENT:" + intent.getId());
    }

    /** couponRef = مرجع منع تكرار تسجيل الكوبون؛ null = مرجع الطلب نفسه (تأكيد بالكوبون دون محاولة دفع). */
    private CarServiceRequest createRequestFromIntent(
            PaymentIntent intent,
            String couponRef
    ) {
        CarServiceRequest req = new CarServiceRequest();

        req.setCustomer(intent.getCustomer());
        req.setCar(intent.getCar());
        req.setServiceOption(intent.getServiceOption());
        req.setProblemDescription(intent.getProblemDescription());
        req.setAppointmentDate(intent.getAppointmentDate());
        req.setAppointmentTime(intent.getAppointmentTime());
        req.setHydraulicTruck(intent.getHydraulicTruck());
        req.setLocation(intent.getLocation());

        req.setPaymentMethod(intent.getPaymentMethod());
        req.setEstimatedPrice(intent.getEstimatedPrice());
        req.setOriginalPrice(intent.getOriginalPrice());
        req.setDiscount(intent.getDiscount());
        req.setVatAmount(intent.getVatAmount());
        req.setCouponValid(intent.getCouponValid());
        req.setPricingMessage(intent.getPricingMessage());

        req.setInitialPaid(true);
        req.setInitialPaymentMethod(intent.getPaymentMethod());
        req.setInitialPaymentStatus(PaymentStatus.PAID);
        req.setInitialPaymentAmount(intent.getEstimatedPrice());
        req.setInitialPaymentAmountHalalah(
                intent.getInitialPaymentAmountHalalah()
        );
        req.setRemainingAmount(0.0);

        req.setCustomerStatus(CustomerRequestStatus.REQUEST_CREATED);
        req.setStaffStatus(StaffRequestStatus.NEW);
        req.setStage(WorkflowStage.NEW_REQUEST);
        req.setCreatedAt(TimeUtil.now());
        req.setLastUpdated(TimeUtil.now());

        User customerUser = req.getCustomer().getUser();

        if (customerUser.getTestTechnician() != null) {
            req.setAssignedTechnician(customerUser.getTestTechnician());
        }

        CarServiceRequest saved = requestRepository.save(req);

        saved.setOrderNumber(
                String.format("ORD-%06d", saved.getId())
        );

        saved = requestRepository.save(saved);

        // إشعار الأدمن بالطلب الجديد
        notificationService.notifyActiveAdminsAboutNewRequest(saved);

        // إشعار العميل
        recordInitialCoupon(saved, intent.getCouponCode(), intent.getCouponValid(),
                intent.getDiscount(), couponRef != null ? couponRef : COUPON_PAYMENT_PREFIX + saved.getId());
        notifyInitialPaymentCustomer(saved);

        socketService.send(
                "/topic/current-orders/"
                        + saved.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(saved)
        );

        socketService.send(
                "/topic/request/" + saved.getId(),
                carServiceRequestService.toDetailsDto(saved)
        );

        socketService.send(
                "/topic/availability",
                appointmentService.getAllAvailability()
        );

        return saved;
    }

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    // إنشاء الدفعة الثانية من الدفع بالتطبيق: للقطع المعتمدة غير المدفوعة فقط
    @Transactional
    public FinalMobilePaymentResponse prepareFinalMobilePayment(
            Integer requestId,
            HttpServletRequest httpRequest
    ) {
        return prepareFinalMobilePayment(requestId, null, httpRequest);
    }

    /** نفس السابق مع كوبون دفعة التقرير (اختياري): المبلغ المرسل لـ Moyasar هو المبلغ بعد الخصم. */
    @Transactional
    public FinalMobilePaymentResponse prepareFinalMobilePayment(
            Integer requestId,
            String couponCode,
            HttpServletRequest httpRequest
    ) {
        User user = authService.getAuthenticatedUser(httpRequest);

        CarServiceRequest request = requestRepository
                .findByIdForUpdate(requestId)
                .orElseThrow(() ->
                        new ApiException("الطلب غير موجود"));

        assertRequestOwner(request, user);

        String normalizedCode = finalCouponCode(request, couponCode, user);
        PartPaymentService.Payable payable = partPaymentService.selectPayable(request, normalizedCode);

        PaymentIntent active = payable.reusableIntent();
        if (active != null) {
            if (active.getGivenId() == null) {
                throw new ApiException("توجد فاتورة دفع قائمة لهذه القطع؛ أكملها أو انتظر انتهاء صلاحيتها");
            }
            return new FinalMobilePaymentResponse(
                    active.getId(),
                    active.getGivenId(),
                    active.getInitialPaymentAmountHalalah(),
                    "SAR",
                    "PREPARED"
            );
        }

        CouponCalculationResponse calc = applyCheckoutCoupon(request, payable, normalizedCode, user);
        if (calc.getFinalPrice() <= 0) {
            // الكوبون غطّى المبلغ كاملًا: تأكيد بدون بوابة، والتطبيق لا يفتح Moyasar (status=PAID)
            PaymentIntent covered = settleFinalByCoupon(request, user, payable, calc, normalizedCode);
            FinalMobilePaymentResponse done = new FinalMobilePaymentResponse(
                    covered.getId(), null, 0, "SAR", PaymentStatus.PAID.name());
            done.setPayment(PaymentSummaryDto.of(covered, PaymentSummaryDto.METHOD_COUPON, "FINAL"));
            return done;
        }

        PaymentIntent intent = newFinalIntent(user, payable, calc, normalizedCode, request.getPaymentMethod());
        int amount = intent.getInitialPaymentAmountHalalah();
        intent.setExpiresAt(TimeUtil.now().plusMinutes(ATTEMPT_VALIDITY_MINUTES));
        intent.setGivenId(UUID.randomUUID().toString());

        intent = paymentIntentRepository.save(intent);
        partPaymentService.attachItems(intent, request, payable);

        FinalMobilePaymentResponse prepared = new FinalMobilePaymentResponse(
                intent.getId(),
                intent.getGivenId(),
                amount,
                "SAR",
                "PREPARED"
        );
        PaymentSummaryDto summary = PaymentSummaryDto.of(intent, PaymentSummaryDto.METHOD_MOYASAR, "FINAL");
        summary.setStatus("PREPARED");
        prepared.setPayment(summary);
        return prepared;
    }

    // تأكيد الدفعة الثانية من التطبيق
    @Transactional
    public ConfirmFinalMobilePaymentResponse confirmFinalMobilePayment(
            ConfirmMobilePaymentRequest dto,
            HttpServletRequest httpRequest
    ) {
        User user = authService.getAuthenticatedUser(httpRequest);
        PaymentIntent intent = paymentIntentRepository
                .findById(dto.getPaymentAttemptId())
                .orElseThrow(() ->
                        new ApiException("Payment attempt not found"));

        if (intent.getType() != PaymentIntentType.FINAL_PAYMENT
                || intent.getReport() == null) {
            throw new ApiException("Not a final payment");
        }

        validateIntentOwner(intent, user);

        if (intent.getPaymentStatus() == PaymentStatus.PAID) {
            CarServiceRequest request = intent.getReport().getRequest();

            ConfirmFinalMobilePaymentResponse already = new ConfirmFinalMobilePaymentResponse(
                    request.getId(),
                    intent.getId(),
                    intent.getPaymentId(),
                    PaymentStatus.PAID.name(),
                    request.getCustomerStatus().name()
            );
            already.setPayment(PaymentSummaryDto.of(intent, PaymentSummaryDto.methodOf(intent.getPaymentMethod()), "FINAL"));
            return already;
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");

        ResponseEntity<Map> response = restTemplate.exchange(
                "https://api.moyasar.com/v1/payments/" + dto.getPaymentId(),
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );

        Map<String, Object> payment = response.getBody();

        if (payment == null) {
            throw new ApiException("Payment not found");
        }

        if (!"paid".equalsIgnoreCase(payment.get("status").toString())) {
            // حالة الفشل مقروءة من Moyasar مباشرة (مصدر موثوق) ومرتبطة بنفس المحاولة: القطع تبقى غير مدفوعة
            Object meta = payment.get("metadata");
            if ("failed".equalsIgnoreCase(payment.get("status").toString())
                    && meta instanceof Map<?, ?> failedMeta
                    && intent.getGivenId() != null
                    && intent.getGivenId().equals(String.valueOf(failedMeta.get("givenId")))) {
                partPaymentService.markIntentFailed(intent.getId(), PaymentStatus.FAILED);
            }
            throw new ApiException(
                    "لم يتم إكمال عملية الدفع، يرجى المحاولة مرة أخرى."
            );
        }

        Integer amount = ((Number) payment.get("amount")).intValue();

        if (!amount.equals(intent.getInitialPaymentAmountHalalah())) {
            throw new ApiException("Amount mismatch");
        }

        if (!"SAR".equals(payment.get("currency").toString())) {
            throw new ApiException("Currency mismatch");
        }

        Object metaObj = payment.get("metadata");

        if (!(metaObj instanceof Map<?, ?> metadata)) {
            throw new ApiException("Metadata missing");
        }

        if (metadata.get("givenId") == null
                || !intent.getGivenId().equals(metadata.get("givenId").toString())) {
            throw new ApiException("GivenId mismatch");
        }

        RequestResponseDto request =
                completePayment(intent, dto.getPaymentId(), moyasarPaidAt(payment));

        ConfirmFinalMobilePaymentResponse confirmed = new ConfirmFinalMobilePaymentResponse(
                request.getId(),
                intent.getId(),
                dto.getPaymentId(),
                PaymentStatus.PAID.name(),
                request.getStatus()
        );
        // ملخص الدفع الموحد بعد التأكيد (الحالة والمرجع والمبالغ بعد الخصم)
        PaymentIntent paid = paymentIntentRepository.findById(intent.getId()).orElse(intent);
        confirmed.setPayment(PaymentSummaryDto.of(paid, PaymentSummaryDto.METHOD_MOYASAR, "FINAL"));
        return confirmed;
    }

    private RequestReport getLatestReport(Integer requestId) {
        return reportRepo.findByRequest_IdAndLatestTrue(requestId)
                .orElseThrow(() -> new ApiException("التقرير غير موجود"));
    }

    private CarServiceRequest getIntentRequest(PaymentIntent intent) {
        if (intent.getType() == PaymentIntentType.FINAL_PAYMENT
                && intent.getReport() != null) {
            return intent.getReport().getRequest();
        }
        return intent.getServiceRequest();
    }

    private RequestApproval getApprovalForReport(RequestReport report) {
        return approvalRepo.findByReport_Id(report.getId())
                .orElseThrow(() -> new ApiException("لا يوجد سجل موافقة للتقرير"));
    }

    // تنسيق لوحة السيارة الإنجليزية
    private String formatEnglishPlate(String plate) {
        if (plate == null || plate.length() < 4) {
            return plate;
        }

        String letters = plate.substring(0, 3);
        String numbers = plate.substring(3);

        return letters + "-" + numbers;
    }

    // تنسيق لوحة السيارة العربية
    private String formatArabicPlate(String plate) {
        if (plate == null || plate.isBlank()) {
            return plate;
        }

        String[] parts = plate.trim().split("\\s+");

        if (parts.length == 4) {
            return parts[0] + " " + parts[1] + " " + parts[2] + " - " + parts[3];
        }

        return plate;
    }

    // استخراج معرف عملية الدفع المكتملة من فاتورة Moyasar
    /** دفعة الفاتورة المكتملة: رقمها ووقت نجاحها (بتوقيت الرياض، أو null). */
    private record InvoicePayment(String id, LocalDateTime paidAt) {
    }

    private InvoicePayment resolveInvoicePayment(String invoiceId, PaymentIntent intent) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");

        ResponseEntity<Map> response = restTemplate.exchange(
                "https://api.moyasar.com/v1/invoices/" + invoiceId,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );

        Map data = response.getBody();

        if (data == null) {
            throw new ApiException("تعذر الحصول على بيانات الفاتورة");
        }

        if (!"paid".equalsIgnoreCase(String.valueOf(data.get("status")))) {
            throw new ApiException("الفاتورة غير مدفوعة لدى مزود الدفع");
        }
        if (!(data.get("amount") instanceof Number invoiceAmount)
                || invoiceAmount.intValue() != intent.getInitialPaymentAmountHalalah()) {
            throw new ApiException("Invoice amount mismatch");
        }
        if (!"SAR".equalsIgnoreCase(String.valueOf(data.get("currency")))) {
            throw new ApiException("Invoice currency mismatch");
        }

        Object paymentsObject = data.get("payments");

        if (!(paymentsObject instanceof java.util.List<?> payments)
                || payments.isEmpty()) {
            throw new ApiException("لا توجد عملية دفع مرتبطة بالفاتورة");
        }

        for (Object item : payments) {
            if (!(item instanceof Map<?, ?> payment)) {
                continue;
            }

            Object status = payment.get("status");
            Object id = payment.get("id");

            if (id != null
                    && status != null
                    && "paid".equalsIgnoreCase(status.toString())
                    && payment.get("amount") instanceof Number paymentAmount
                    && paymentAmount.intValue() == intent.getInitialPaymentAmountHalalah()
                    && "SAR".equalsIgnoreCase(String.valueOf(payment.get("currency")))) {
                return new InvoicePayment(id.toString(), moyasarPaidAt(payment));
            }
        }

        throw new ApiException("لم يتم العثور على عملية دفع مكتملة");
    }

    /** يتحقق من الدفعة لدى Moyasar ويعيد وقت نجاحها (بتوقيت الرياض، أو null إن لم يُعرف). */
    private LocalDateTime verifyMoyasarPayment(String paymentId, PaymentIntent intent) {
        return verifyMoyasarPayment(paymentId, intent, null);
    }

    private LocalDateTime verifyMoyasarPayment(String paymentId, PaymentIntent intent, LocalDateTime eventCreatedAt) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(secretKey, "");
        ResponseEntity<Map> response = restTemplate.exchange(
                "https://api.moyasar.com/v1/payments/" + paymentId,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );
        Map<?, ?> payment = response.getBody();
        if (payment == null
                || !paymentId.equals(String.valueOf(payment.get("id")))
                || !"paid".equalsIgnoreCase(String.valueOf(payment.get("status")))
                || !(payment.get("amount") instanceof Number amount)
                || amount.intValue() != intent.getInitialPaymentAmountHalalah()
                || !"SAR".equalsIgnoreCase(String.valueOf(payment.get("currency")))) {
            throw new ApiException("Moyasar payment validation failed");
        }
        Object metadataValue = payment.get("metadata");
        if (!(metadataValue instanceof Map<?, ?> metadata)
                || !intent.getGivenId().equals(String.valueOf(metadata.get("givenId")))) {
            throw new ApiException("Moyasar payment reference mismatch");
        }
        return moyasarPaidAt(payment, eventCreatedAt);
    }

    private void validateIntentOwner(PaymentIntent intent, User user) {
        if (user == null || user.getCustomer() == null || intent.getCustomer() == null
                || !intent.getCustomer().getId().equals(user.getCustomer().getId())) {
            throw new ApiException("Payment attempt does not belong to this customer", 403);
        }
        validateIntentLinks(intent);
    }

    private void validateIntentLinks(PaymentIntent intent) {
        if (intent.getCustomer() == null) {
            throw new ApiException("Payment attempt has no customer");
        }
        if (intent.getType() == PaymentIntentType.FINAL_PAYMENT) {
            if (intent.getReport() == null || intent.getReport().getRequest() == null
                    || intent.getReport().getRequest().getCustomer() == null
                    || !intent.getCustomer().getId().equals(
                            intent.getReport().getRequest().getCustomer().getId())) {
                throw new ApiException("Final payment is not linked to its customer and report");
            }
        } else if (intent.getServiceRequest() != null
                && (intent.getServiceRequest().getCustomer() == null
                || !intent.getCustomer().getId().equals(
                        intent.getServiceRequest().getCustomer().getId()))) {
            throw new ApiException("Payment attempt is not linked to its customer and request");
        }
    }
}
