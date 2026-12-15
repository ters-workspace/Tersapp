package org.example.tears.Model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.example.tears.Enums.CouponCustomerType;
import org.example.tears.Enums.CouponRewardType;
import org.example.tears.Enums.CouponStage;
import org.example.tears.Enums.CouponType;
import org.example.tears.Enums.ServiceOption;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Data
@Entity
@Table(name = "coupons")
@AllArgsConstructor
@NoArgsConstructor
public class Coupon {

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Integer id;

        // كود الكوبون
        @Column(unique = true, nullable = false)
        @NotBlank(message = "لايمكن ترك كوبون الخصم فارغا")
        private String code;

        // نسبة خصم %
        @Min(value = 1, message = "نسبة الخصم يجب أن تكون أكبر من صفر")
        @Max(value = 100, message = "نسبة الخصم لا يمكن أن تتجاوز 100%")
        private Integer discountPercentage;

        // خصم ثابت بالريال
        @Min(value = 1, message = "الخصم الثابت يجب أن يكون أكبر من صفر")
        private Integer fixedDiscount;

        private String title;

        private String description;

        // أقل مبلغ مسموح لتطبيق الكوبون
        @Min(value = 0, message = "الحد الأدنى للطلب لا يمكن أن يكون سالبا")
        private Integer minimumOrderPrice;

        // أقصى خصم لو كان الكوبون نسبة
        @Min(value = 0, message = "أقصى خصم لا يمكن أن يكون سالبا")
        private Integer maxDiscountAmount;

        // هل الكوبون مفعل؟
        private boolean active = true;
        private boolean autoActivationPending = false;

        // تاريخ الانتهاء
        @NotNull(message = "لايمكن ترك تاريخ الانتهاء فارغا")
        private LocalDate expiryDate;

        // عدد مرات الاستخدام المسموحة
        @NotNull(message = "لايمكن ترك عدد مرات استخدام الكوبون فارغا")
        @Min(value = 1, message = "عدد مرات الاستخدام يجب أن يكون أكبر من صفر")
        private Integer usageLimit;

        // عدد مرات الاستخدام الحالية
        @Min(value = 0, message = "عدد الاستخدامات لا يمكن أن يكون سالبا")
        private Integer usedCount = 0;

        // هل الكوبون لمستخدم واحد فقط؟
        private boolean oneTimePerUser = false;

        // الخدمة التي ينطبق عليها الكوبون
        @NotNull(message = "لايمكن ترك نوع الخدمة فارغا")
        @Enumerated(EnumType.STRING)
        private ServiceOption serviceOption;

        @Enumerated(EnumType.STRING)
        @Column(nullable = false)
        private CouponCustomerType customerType =
                CouponCustomerType.ALL_CUSTOMERS;

        // العملاء الخاصون (KAN-140). لا تُرسل ككيانات في JSON (بيانات حساسة وحلقة Customer↔User)؛ تظهر كـ eligibleCustomerIds
        @JsonIgnore
        @ToString.Exclude
        @EqualsAndHashCode.Exclude
        @ManyToMany
        @JoinTable(
                name = "coupon_eligible_customers",
                joinColumns = @JoinColumn(name = "coupon_id"),
                inverseJoinColumns = @JoinColumn(name = "customer_id")
        )
        private Set<Customer> eligibleCustomers = new HashSet<>();

        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private LocalDateTime activationDate;

        // ===== KAN-133: نوع الكوبون وقواعده =====
        @Enumerated(EnumType.STRING)
        @Column(length = 32)
        private CouponType couponType = CouponType.GENERAL;

        // KAN-136 / KAN-139: الخدمة الأولية أو التقرير أو الاثنين (null = الاثنين كما كان)
        @Enumerated(EnumType.STRING)
        @Column(length = 16)
        private CouponStage applicableStage = CouponStage.BOTH;

        // صاحب كوبون التسويق / الأصدقاء والعائلة (يكسب العمولة)
        @ManyToOne
        @JoinColumn(name = "owner_customer_id")
        @ToString.Exclude
        @EqualsAndHashCode.Exclude
        @JsonIgnore
        private Customer owner;

        @Enumerated(EnumType.STRING)
        @Column(length = 16)
        private CouponRewardType rewardType;

        // FIXED: ريال لكل استخدام، PERCENTAGE: نسبة من المبلغ المدفوع بعد الخصم
        @Min(value = 0, message = "قيمة العمولة لا يمكن أن تكون سالبة")
        private Double rewardValue;

        @JsonProperty("eligibleCustomerIds")
        public java.util.List<Integer> eligibleCustomerIds() {
                return eligibleCustomers == null ? java.util.List.of() : eligibleCustomers.stream()
                        .map(Customer::getId).filter(java.util.Objects::nonNull).sorted().toList();
        }

        @JsonProperty("ownerCustomerId")
        public Integer ownerCustomerId() {
                return owner == null ? null : owner.getId();
        }

        public CouponType effectiveType() {
                return couponType == null ? CouponType.GENERAL : couponType;
        }

        public CouponStage effectiveStage() {
                return applicableStage == null ? CouponStage.BOTH : applicableStage;
        }

}