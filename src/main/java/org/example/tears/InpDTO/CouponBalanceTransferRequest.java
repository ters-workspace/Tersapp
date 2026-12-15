package org.example.tears.InpDTO;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.example.tears.Enums.CouponType;

/** تحويل رصيد كوبون إلى المحفظة لاستخدامه داخل التطبيق. */
@Data
public class CouponBalanceTransferRequest {
    // MARKETING أو FRIENDS_FAMILY
    @NotNull(message = "نوع الرصيد مطلوب")
    private CouponType balanceKind;

    @NotNull(message = "المبلغ مطلوب")
    @Min(value = 1, message = "المبلغ يجب أن يكون أكبر من صفر")
    private Integer amount; // بالهللة
}
