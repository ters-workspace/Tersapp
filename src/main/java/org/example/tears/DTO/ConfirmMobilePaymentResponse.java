package org.example.tears.DTO;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ConfirmMobilePaymentResponse {

        private Integer requestId;
        private String orderNumber;
        private Integer paymentIntentId;
        private String requestStatus;
        private String serviceOption;
        private String location;
        private String appointmentDate;
        private String carInfo;
        private String plateNumberArabic;
        private String plateNumberEnglish;
        private Double totalAmount;
        private Integer paymentAttemptId;
        private String paymentId;
        private String paymentStatus;

        // ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة)
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private PaymentSummaryDto payment;

        public ConfirmMobilePaymentResponse(Integer requestId, String orderNumber, Integer paymentIntentId,
                                            String requestStatus, String serviceOption, String location,
                                            String appointmentDate, String carInfo, String plateNumberArabic,
                                            String plateNumberEnglish, Double totalAmount, Integer paymentAttemptId,
                                            String paymentId, String paymentStatus) {
                this(requestId, orderNumber, paymentIntentId, requestStatus, serviceOption, location,
                        appointmentDate, carInfo, plateNumberArabic, plateNumberEnglish, totalAmount,
                        paymentAttemptId, paymentId, paymentStatus, null);
        }
}
