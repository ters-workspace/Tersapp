package org.example.tears.Enums;

public enum PaymentMethod {
    APPLE_PAY,
    MADA,
    VISA,
    TAMARA,
    TABBY,
    WALLET,
    BASITAH,
    // كوبون يغطي المبلغ كاملًا (لا بوابة ولا محفظة). يتطلب database/08: أعمدة طريقة الدفع VARCHAR
    COUPON
}
