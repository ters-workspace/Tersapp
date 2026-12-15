package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Enums.CouponRewardType;
import org.example.tears.Enums.CouponType;

import java.time.LocalDate;

/** كوبون يملكه العميل الحالي (تسويق / أصدقاء وعائلة) مع عدد استخداماته وما كسبه منه. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OwnedCouponDto {
    private Integer id;
    private String code;
    private String title;
    private CouponType couponType;
    private CouponRewardType rewardType;
    private Double rewardValue;
    private boolean active;
    private LocalDate expiryDate;
    private long usageCount;
    private long earned;
    private double earnedSar;
    // هل يمكن سحب الرصيد الناتج منه
    private boolean withdrawable;
}
