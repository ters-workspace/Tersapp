package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ConfirmFinalMobilePaymentResponse {

    private Integer requestId;
    private Integer paymentIntentId;
    private String paymentId;
    private String paymentStatus;
    private String requestStatus;

    // ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة)
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private PaymentSummaryDto payment;

    public ConfirmFinalMobilePaymentResponse(Integer requestId, Integer paymentIntentId, String paymentId,
                                             String paymentStatus, String requestStatus) {
        this(requestId, paymentIntentId, paymentId, paymentStatus, requestStatus, null);
    }
}