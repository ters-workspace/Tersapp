package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** رصيد كوبونات العميل الحالي (KAN-134 / KAN-135). المبالغ بالهللة ومعها الريال. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CouponBalanceDto {
    // رصيد كوبون التسويق: يُحوَّل للمحفظة أو يُطلب سحبه
    private long marketingBalance;
    private double marketingBalanceSar;
    // رصيد كوبون الأصدقاء والعائلة: يُحوَّل للمحفظة فقط
    private long friendsFamilyBalance;
    private double friendsFamilyBalanceSar;
    // ما يمكن طلب سحبه (= رصيد التسويق)
    private long withdrawableBalance;
    private double withdrawableBalanceSar;
}
