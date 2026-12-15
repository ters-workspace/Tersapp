package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class MobilePaymentResponse {

    private Integer orderId;

    private Integer paymentAttemptId;

    private String givenId;

    private Integer amount;

    private String currency;

    private String description;

    private String paymentStatus;

    // ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة)
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private PaymentSummaryDto payment;

    public MobilePaymentResponse(Integer orderId, Integer paymentAttemptId, String givenId, Integer amount,
                                 String currency, String description, String paymentStatus) {
        this(orderId, paymentAttemptId, givenId, amount, currency, description, paymentStatus, null);
    }

}