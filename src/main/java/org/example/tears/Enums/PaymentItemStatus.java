package org.example.tears.Enums;

// حالة القطعة داخل محاولة دفع واحدة (payment_intent_part)
public enum PaymentItemStatus {
    PENDING,    // المحاولة قائمة ولم تُؤكَّد
    PAID,       // أكّد مزود الدفع/المحفظة السداد واعتُمدت القطعة مدفوعة بهذه المحاولة
    FAILED,     // فشلت المحاولة أو أُلغيت
    EXPIRED,    // انتهت صلاحية المحاولة دون سداد
    DUPLICATE   // وصل سداد لقطعة مدفوعة مسبقًا بمحاولة أخرى: يحتاج استردادًا يدويًا
}
