package org.example.tears.Enums;

/** نوع الكوبون (KAN-133). GENERAL = الكوبونات الحالية كما كانت. */
public enum CouponType {
    // خصم عادي (السلوك السابق)
    GENERAL,
    // كوبون تسويق: له صاحب (مسوّق) يكسب عمولة؛ رصيده يُستخدم داخل التطبيق أو يُطلب سحبه
    MARKETING,
    // كوبون الأصدقاء والعائلة: له صاحب يكسب عمولة؛ رصيده داخل التطبيق فقط ولا يُسحب
    FRIENDS_FAMILY,
    // كوبون شخصي لعميل محدد ولمرة واحدة فقط
    PERSONAL;

    /** هل يكسب صاحب الكوبون رصيدًا عند استخدامه؟ */
    public boolean earnsBalance() {
        return this == MARKETING || this == FRIENDS_FAMILY;
    }

    /** هل يسمح بسحب رصيده؟ */
    public boolean withdrawable() {
        return this == MARKETING;
    }
}
