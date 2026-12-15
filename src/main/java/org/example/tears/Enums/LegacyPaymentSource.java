package org.example.tears.Enums;

/**
 * مصدر دليل السداد لسجل قطعة رُحِّل من الدفع الكامل القديم (قبل الدفع لكل قطعة).
 * LEGACY_INTENT: محاولة FINAL_PAYMENT مدفوعة (payment_intent_id).
 * LEGACY_WALLET: حركة محفظة FINAL-<رقم الطلب> بلا محاولة دفع (wallet_transaction_id، و payment_intent_id = NULL).
 */
public enum LegacyPaymentSource {
    LEGACY_INTENT,
    LEGACY_WALLET
}
