package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CheckoutResponse {
    String paymentIntentId;
    String invoiceId;
    String checkoutUrl;
    Integer amount;

    // ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة)
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    PaymentSummaryDto payment;

    public CheckoutResponse(String paymentIntentId, String invoiceId, String checkoutUrl, Integer amount) {
        this.paymentIntentId = paymentIntentId;
        this.invoiceId = invoiceId;
        this.checkoutUrl = checkoutUrl;
        this.amount = amount;
    }
}
