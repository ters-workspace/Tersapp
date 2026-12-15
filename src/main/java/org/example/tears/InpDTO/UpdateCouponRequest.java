package org.example.tears.InpDTO;
import lombok.Data;
import org.example.tears.Enums.CouponCustomerType;
import org.example.tears.Enums.ServiceOption;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class UpdateCouponRequest {

    private String title;
    private String description;
    private ServiceOption serviceOption;
    private String code;
    private Integer discountPercentage;
    private Integer fixedDiscount;
    private Integer maxDiscountAmount;
    private Integer minimumOrderPrice;
    private Integer usageLimit;
    private CouponCustomerType customerType;
    private LocalDate expiryDate;
    private LocalDateTime updatedAt;
    private LocalDateTime activationDate;

    // العملاء الخاصون: null = بدون تغيير، [] = إزالة التخصيص
    private java.util.List<Integer> eligibleCustomerIds;

    private Boolean oneTimePerUser;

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
