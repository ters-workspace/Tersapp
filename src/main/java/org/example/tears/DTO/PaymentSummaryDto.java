package org.example.tears.DTO;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Enums.PaymentMethod;
import org.example.tears.Model.PaymentIntent;

/**
 * ملخص دفع موحد للتطبيق في كل مسارات الدفع (Moyasar / المحفظة / الكوبون الكامل).
 * يُضاف كحقل "payment" دون تغيير الحقول الموجودة في الاستجابات.
 * كل المبالغ يحسبها الخادم؛ لا يُعتمد أي مبلغ يرسله التطبيق.
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PaymentSummaryDto {

    /** MOYASAR أو WALLET أو COUPON (مغطى بالكامل بالكوبون). */
    private String method;

    /** INITIAL (إنشاء الطلب) أو FINAL (دفعة القطع/التقرير) أو WALLET_TOPUP. */
    private String stage;

    private Double originalAmount;
    private Double discountAmount;
    private Double finalAmount;
    private Integer finalAmountHalalah;
    private String currency = "SAR";
    private String couponCode;

    /** PREPARED / INITIATED / PAID / FAILED / EXPIRED ... */
    private String status;

    // الطلب المُنشأ/المدفوع (يظهر عند التأكيد بالكوبون دون محاولة دفع)
    private Integer requestId;
    private Integer paymentIntentId;

    /** معرّف Moyasar، أو مرجع المحفظة/الكوبون الداخلي. */
    private String paymentReference;

    private String invoiceId;
    private String checkoutUrl;

    /** الرصيد المتبقي في المحفظة بالهللة (لمسارات المحفظة). */
    private Integer walletBalanceHalalah;

    public static final String METHOD_MOYASAR = "MOYASAR";
    public static final String METHOD_WALLET = "WALLET";
    public static final String METHOD_COUPON = "COUPON";

    public static PaymentSummaryDto of(PaymentIntent intent, String method, String stage) {
        PaymentSummaryDto dto = new PaymentSummaryDto();
        dto.setMethod(method);
        dto.setStage(stage);
        if (intent == null) {
            return dto;
        }
        dto.setPaymentIntentId(intent.getId());
        dto.setOriginalAmount(intent.getOriginalPrice());
        dto.setDiscountAmount(intent.getDiscount());
        dto.setFinalAmount(intent.getInitialPaymentAmount());
        dto.setFinalAmountHalalah(intent.getInitialPaymentAmountHalalah());
        dto.setCouponCode(Boolean.TRUE.equals(intent.getCouponValid()) ? intent.getCouponCode() : null);
        dto.setStatus(intent.getPaymentStatus() == null ? null : intent.getPaymentStatus().name());
        dto.setPaymentReference(intent.getPaymentId());
        dto.setInvoiceId(intent.getInvoiceId());
        dto.setCheckoutUrl(intent.getCheckoutUrl());
        return dto;
    }

    /** طريقة الدفع الموحدة من طريقة الدفع المخزنة. */
    public static String methodOf(PaymentMethod method) {
        if (method == PaymentMethod.COUPON) {
            return METHOD_COUPON;
        }
        return method == PaymentMethod.WALLET ? METHOD_WALLET : METHOD_MOYASAR;
    }
}
