package org.example.tears.InpDTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.tears.Enums.CouponCustomerType;
import org.example.tears.Enums.ServiceOption;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateCouponRequest {

    private String code;

    private String title;

    private String description;

    private Integer discountPercentage;

    private Integer fixedDiscount;

    private Integer usageLimit;

    private Integer minimumOrderPrice;

    private Integer maxDiscountAmount;

    private LocalDate expiryDate;

    private LocalDateTime activationDate;

    private CouponCustomerType customerType =
            CouponCustomerType.ALL_CUSTOMERS;

    private Boolean oneTimePerUser = false;

    private List<Integer> eligibleCustomerIds;

    private ServiceOption serviceOption;

    // ===== KAN-133..136: نوع الكوبون وقواعده (اختيارية؛ الافتراضي GENERAL و BOTH كما كان) =====
    private org.example.tears.Enums.CouponType couponType;

    // SERVICE = الخدمة الأولية، REPORT = بنود التقرير، BOTH = الاثنين
    private org.example.tears.Enums.CouponStage applicableStage;

    // صاحب كوبون التسويق / الأصدقاء والعائلة
    private Integer ownerCustomerId;

    // عمولة صاحب الكوبون لكل استخدام ناجح: FIXED (ريال) أو PERCENTAGE (% من المدفوع)
    private org.example.tears.Enums.CouponRewardType rewardType;

    private Double rewardValue;
}
