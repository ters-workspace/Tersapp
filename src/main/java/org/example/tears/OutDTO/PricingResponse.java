package org.example.tears.OutDTO;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import org.example.tears.Api.LocalizedMessageHolder;

@Data
public class PricingResponse implements LocalizedMessageHolder {

    public boolean couponValid;

    public String message;

    public double originalPrice;

    public double discount;

    public double vatAmount;

    public double finalPrice;

    // الرسالة الموحدة (تُملأ تلقائيًا حسب لغة الطلب)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String messageKey;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String messageAr;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String messageEn;
}
