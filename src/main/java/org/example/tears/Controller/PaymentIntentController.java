package org.example.tears.Controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.example.tears.DTO.*;
import org.example.tears.InpDTO.CreateRequestStepDto;
import org.example.tears.OutDTO.RequestResponseDto;
import org.example.tears.Service.PaymentIntentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/tears/payment")
@RequiredArgsConstructor
public class PaymentIntentController {

        private final PaymentIntentService paymentIntentService;

    @PostMapping("/checkout")
    public ResponseEntity<CheckoutResponse> createCheckout(
            HttpServletRequest request,
            @RequestBody CreateRequestStepDto dto
    ) {
        return ResponseEntity.ok(
                paymentIntentService.createCheckout(request, dto)
        );
    }

    @PostMapping("/moyasar/callback")
    public ResponseEntity<String> moyasarCallback(
            @RequestBody Map<String, Object> payload
    ) {
        paymentIntentService.handleInvoiceCallback(payload);
        return ResponseEntity.ok("OK");
    }
    @GetMapping("/intent/{paymentIntentId}/result")
    public ResponseEntity<RequestResponseDto> getPaymentResult(
            @PathVariable Integer paymentIntentId,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(
                paymentIntentService.getPaymentResult(paymentIntentId, request)
        );
    }

    @PostMapping("/wallet/pay-request")
    public ResponseEntity<RequestResponseDto> payRequestWithWallet(
            HttpServletRequest request,
            @RequestBody CreateRequestStepDto dto
    ) {
        return ResponseEntity.ok(
                paymentIntentService.payRequestWithWallet(request, dto)
        );
    }

    @PostMapping("/requests/{requestId}/final-payment")
    public CheckoutResponse createFinalPayment(
            @PathVariable Integer requestId,
            @RequestParam(required = false) String couponCode,
            HttpServletRequest request
    ) {

        // couponCode اختياري (كوبون دفعة التقرير)؛ المبلغ يحسبه الخادم دائمًا
        return paymentIntentService.createFinalCheckout(
                requestId,
                couponCode,
                request
        );
    }

    @PostMapping("/final/callback")
    public ResponseEntity<String> finalPaymentCallback(
            @RequestBody Map<String,Object> payload
    ){
        paymentIntentService.handleFinalInvoiceCallback(payload);
        return ResponseEntity.ok("OK");

    }


    @PostMapping("/mobile/prepare")
    public ResponseEntity<MobilePaymentResponse> prepareMobilePayment(
            HttpServletRequest request,
            @RequestBody CreateRequestStepDto dto
    ) {

        return ResponseEntity.ok(
                paymentIntentService.prepareMobilePayment(request, dto)
        );
    }

    @PostMapping("/mobile/confirm")
    public ResponseEntity<ConfirmMobilePaymentResponse> confirmMobilePayment(
            @RequestBody ConfirmMobilePaymentRequest dto,
            HttpServletRequest request
    ) {

        return ResponseEntity.ok(
                paymentIntentService.confirmMobilePayment(dto, request)
        );

    }

    @PostMapping("/webhook")
    public ResponseEntity<String> webhook(
            // Moyasar يرسل secret_token داخل الجسم؛ الترويسة اختيارية للتوافق مع الاستخدام السابق
            @RequestHeader(value = "X-Moyasar-Token", required = false) String token,
            @RequestBody String body
    ) {
        paymentIntentService.handleWebhook(token, body);
        return ResponseEntity.ok("OK");
    }

    @PostMapping("/mobile/final/confirm")
    public ResponseEntity<ConfirmFinalMobilePaymentResponse> confirmFinalMobilePayment(
            @RequestBody ConfirmMobilePaymentRequest dto,
            HttpServletRequest request
    ) {

        ConfirmFinalMobilePaymentResponse response =
                paymentIntentService.confirmFinalMobilePayment(dto, request);


        return ResponseEntity.ok(response);
    }


    @PostMapping("/mobile/final/prepare/{requestId}")
    public ResponseEntity<FinalMobilePaymentResponse> prepareFinalMobilePayment(
            @PathVariable Integer requestId,
            @RequestParam(required = false) String couponCode,
            HttpServletRequest request
    ) {

        // couponCode اختياري: المبلغ المرسل لـ Moyasar هو المبلغ بعد خصم الكوبون؛
        // كوبون يغطي المبلغ كاملًا يعيد status=PAID دون فتح بوابة الدفع
        FinalMobilePaymentResponse response =
                paymentIntentService.prepareFinalMobilePayment(
                        requestId,
                        couponCode,
                        request
                );

        return ResponseEntity.ok(response);
    }


    @GetMapping("/success")
    public ResponseEntity<String> success() {
        return ResponseEntity.ok("Payment success. You can close this page.");
    }

    @GetMapping("/cancel")
    public ResponseEntity<String> cancel() {
        return ResponseEntity.ok("Payment cancelled.");
    }
}
