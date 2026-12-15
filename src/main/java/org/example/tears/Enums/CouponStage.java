package org.example.tears.Enums;

/** على أي دفعة يطبق الكوبون (KAN-136 / KAN-139): الخدمة الأولية، أو التقرير (القطع والأجور)، أو الاثنين. */
public enum CouponStage {
    SERVICE,
    REPORT,
    BOTH;

    public boolean allows(CouponStage paymentStage) {
        return this == BOTH || paymentStage == null || this == paymentStage;
    }
}
