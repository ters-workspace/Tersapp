package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class FinalMobilePaymentResponse {

    private Integer paymentAttemptId;

    private String givenId;

    private Integer amount;

    private String currency;

    private String status;

    // ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة)
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private PaymentSummaryDto payment;

    public FinalMobilePaymentResponse(Integer paymentAttemptId, String givenId, Integer amount, String currency,
                                      String status) {
        this(paymentAttemptId, givenId, amount, currency, status, null);
    }
}