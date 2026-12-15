package org.example.tears.Enums;

/** حركات رصيد الكوبون (KAN-138). */
public enum CouponBalanceTxType {
    // عمولة استخدام ناجح (+)
    EARNED,
    // تحويل للمحفظة لاستخدامه داخل التطبيق (-)
    TRANSFERRED_TO_WALLET,
    // حجز مبلغ طلب سحب (-)
    WITHDRAWAL_REQUESTED,
    // إرجاع مبلغ طلب سحب مرفوض (+)
    WITHDRAWAL_RETURNED;

    public boolean isCredit() {
        return this == EARNED || this == WITHDRAWAL_RETURNED;
    }
}
