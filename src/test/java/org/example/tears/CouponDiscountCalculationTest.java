package org.example.tears;

import org.example.tears.Model.Coupon;
import org.example.tears.Service.CouponService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CouponDiscountCalculationTest {
    private final CouponService service = new CouponService(null, null, null);

    @Test
    void percentageDiscountHonorsMaximum() {
        Coupon coupon = new Coupon();
        coupon.setDiscountPercentage(25);
        coupon.setMaxDiscountAmount(30);
        assertEquals(30.0, service.calculateDiscountAmount(coupon, 200.0));
    }

    @Test
    void fixedDiscountCannotExceedPayableAmount() {
        Coupon coupon = new Coupon();
        coupon.setFixedDiscount(500);
        assertEquals(42.0, service.calculateDiscountAmount(coupon, 42.0));
    }

    @Test
    void combinedDiscountIsCappedAtPayableAmount() {
        Coupon coupon = new Coupon();
        coupon.setDiscountPercentage(50);
        coupon.setFixedDiscount(60);
        assertEquals(100.0, service.calculateDiscountAmount(coupon, 100.0));
    }
}
