package org.example.tears.InpDTO;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** طلب سحب رصيد كوبون التسويق (رصيد الأصدقاء والعائلة لا يُسحب). */
@Data
public class CouponWithdrawalCreateRequest {
    @NotNull(message = "المبلغ مطلوب")
    @Min(value = 100, message = "أقل مبلغ للسحب 1 ريال")
    private Integer amount; // بالهللة

    @NotBlank(message = "رقم الآيبان مطلوب")
    @Pattern(regexp = "^SA[0-9]{22}$", message = "رقم الآيبان غير صحيح (SA متبوعًا بـ 22 رقمًا)")
    private String iban;

    // اختياري: MARKETING (الافتراضي). FRIENDS_FAMILY مرفوض دائمًا (داخل التطبيق فقط)
    private org.example.tears.Enums.CouponType balanceKind;

    @Size(max = 500, message = "الملاحظة طويلة جدًا")
    private String note;
}
