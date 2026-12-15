package org.example.tears.DTO;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Api.LocalizedMessageHolder;

@Data
@NoArgsConstructor
public class CouponCalculationResponse implements LocalizedMessageHolder {

    private Boolean couponValid;

    private String message;

    private Double originalPrice;

    private Double vatAmount;

    private Double priceBeforeVat;

    private Double discountAmount;

    private Double finalPrice;

    // الرسالة الموحدة (تُملأ تلقائيًا حسب لغة الطلب)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String messageKey;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String messageAr;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String messageEn;

    public CouponCalculationResponse(Boolean couponValid, String message, Double originalPrice, Double vatAmount,
                                     Double priceBeforeVat, Double discountAmount, Double finalPrice) {
        this.couponValid = couponValid;
        this.message = message;
        this.originalPrice = originalPrice;
        this.vatAmount = vatAmount;
        this.priceBeforeVat = priceBeforeVat;
        this.discountAmount = discountAmount;
        this.finalPrice = finalPrice;
    }
}
