package org.example.tears.Enums;

import lombok.Getter;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * قوالب الإشعارات حسب ملف Figma «Notification Content System».
 * كل قالب: النوع والتصنيف والقسم + العنوان والنص بالعربية والإنجليزية مع متغيرات {name}.
 * القوالب المنفذة هنا هي فقط المرتبطة بأحداث موجودة فعليًا في النظام
 * (قاعدة Figma: لا تُرسل إشعارات ميزة غير متوفرة فعليًا).
 */
@Getter
public enum NotificationTemplate {

    // ===== 01 · الحساب والأمان =====
    CAR_ADDED(NotificationType.CAR_ADDED, NotificationCategory.ACCOUNT, NotificationSection.PROFILE,
            "🚘 كذا تمام يا {firstName}!",
            "أضفنا سيارتك، والحين تقدر تطلب خدماتها بكل سهولة.",
            "🚘 All set, {firstName}!",
            "Your car has been added. You can now request services for it easily."),
    ACCOUNT_UPDATED(NotificationType.ACCOUNT_UPDATED, NotificationCategory.ACCOUNT, NotificationSection.PROFILE,
            "👌 تم يا {firstName}!",
            "تعديلات حسابك انحفظت، أمورك طيبة.",
            "👌 Done, {firstName}!",
            "Your account changes have been saved."),

    // ===== 02 · رحلة الطلب =====
    REQUEST_CREATED(NotificationType.REQUEST_CREATED, NotificationCategory.REQUEST, NotificationSection.REQUESTS,
            "📦 أبشر يا {firstName}!",
            "وصلنا طلبك #{orderId}، وبنعلّمك بكل جديد أول بأول.",
            "📦 Got it, {firstName}!",
            "We received your order #{orderId} and will keep you posted on every update."),
    PAYMENT_SUCCEEDED(NotificationType.PAYMENT_SUCCEEDED, NotificationCategory.PAYMENT, NotificationSection.REQUESTS,
            "💚 وصلنا الدفع، يعطيك العافية!",
            "استلمنا {amount} ر.س لطلب #{orderId}. كل شيء تمام.",
            "💚 Payment received, thank you!",
            "We received SAR {amount} for order #{orderId}. Everything is set."),
    PAYMENT_FAILED(NotificationType.PAYMENT_FAILED, NotificationCategory.PAYMENT, NotificationSection.REQUESTS,
            "😅 الدفع ما ضبط",
            "يا {firstName}، ما اكتمل دفع طلب #{orderId}. جرّب مرة ثانية أو غيّر البطاقة.",
            "😅 Payment didn't go through",
            "{firstName}, the payment for order #{orderId} was not completed. Try again or use another card."),
    REQUEST_IN_PREPARATION(NotificationType.REQUEST_STATUS_CHANGED, NotificationCategory.REQUEST, NotificationSection.REQUESTS,
            "🛠️ طلبك تحت التجهيز",
            "أبشر يا {firstName}، شغالين على طلب #{orderId}.",
            "🛠️ Your order is being prepared",
            "Good news, {firstName}: we are working on order #{orderId}."),
    PROVIDER_ASSIGNED(NotificationType.REQUEST_ASSIGNED, NotificationCategory.REQUEST, NotificationSection.REQUESTS,
            "👨‍🔧 لقينا لك المختص!",
            "يا {firstName}، {providerName} بيهتم بطلبك #{orderId}.",
            "👨‍🔧 We found your specialist!",
            "{firstName}, {providerName} will take care of your order #{orderId}."),
    SERVICE_STARTED(NotificationType.SERVICE_STARTED, NotificationCategory.SERVICE, NotificationSection.REQUESTS,
            "🔧 بدأنا الشغل!",
            "بدأنا خدمة {serviceName} في طلب #{orderId}.",
            "🔧 Work has started!",
            "We started the {serviceName} service for order #{orderId}."),
    SERVICE_COMPLETED(NotificationType.REQUEST_DELIVERED, NotificationCategory.SERVICE, NotificationSection.REQUESTS,
            "🎉 خلصنا يا {firstName}!",
            "خدمة {serviceName} خلصت، وعساك على القوة ومشاويرك آمنة! 🚘",
            "🎉 All done, {firstName}!",
            "Your {serviceName} service is complete. Safe travels! 🚘"),
    REQUEST_CANCELLED(NotificationType.REQUEST_CANCELLED, NotificationCategory.REQUEST, NotificationSection.REQUESTS,
            "👌 تم إلغاء طلبك",
            "ألغينا طلب #{orderId}. وحنا بالخدمة متى ما احتجتنا.",
            "👌 Your order was cancelled",
            "Order #{orderId} has been cancelled. We're here whenever you need us."),

    // ===== 04 · العروض والأسعار والدفع =====
    OFFER_APPROVED(NotificationType.QUOTATION_UPDATED, NotificationCategory.QUOTATION, NotificationSection.REQUESTS,
            "👍 على بركة الله!",
            "يا {firstName}، اعتمدنا موافقتك على عرض {serviceName}.",
            "👍 Approval confirmed!",
            "{firstName}, we have recorded your approval of the {serviceName} offer."),
    EXTRA_COST_APPROVAL(NotificationType.QUOTATION_SENT, NotificationCategory.QUOTATION, NotificationSection.REQUESTS,
            "💳 نحتاج موافقتك يا {firstName}",
            "فيه تكلفة إضافية على طلب #{orderId}. راجعها وقرّر براحتك.",
            "💳 We need your approval, {firstName}",
            "There is an additional cost on order #{orderId}. Review it and decide at your convenience."),
    REFUND_COMPLETED(NotificationType.REFUND_COMPLETED, NotificationCategory.PAYMENT, NotificationSection.REQUESTS,
            "💚 تم الاسترداد!",
            "يا {firstName}، رجعنا {amount} ر.س. ظهورها بحسابك يعتمد على البنك.",
            "💚 Refund completed!",
            "{firstName}, we refunded SAR {amount}. When it appears depends on the payment method."),

    // ===== 07 · الكوبونات والمكافآت =====
    COUPON_NEW(NotificationType.COUPON_AVAILABLE, NotificationCategory.COUPON, NotificationSection.COUPONS,
            "🎁 هذي لك يا {firstName}!",
            "خذ كود {couponCode} ووفر {discount} على طلبك الجاي قبل {date}.",
            "🎁 This one's for you, {firstName}!",
            "Use code {couponCode} to save {discount} on your next order before {date}."),
    COUPON_EXPIRING(NotificationType.COUPON_EXPIRING, NotificationCategory.COUPON, NotificationSection.COUPONS,
            "⏳ لا يطير عليك الخصم!",
            "يا {firstName}، كود {couponCode} باقي له {hours} ساعة وينتهي.",
            "⏳ Don't miss your discount!",
            "{firstName}, code {couponCode} expires in {hours} hours."),
    COUPON_APPLIED(NotificationType.COUPON_APPLIED, NotificationCategory.COUPON, NotificationSection.COUPONS,
            "🎉 يا سلام، ضبط الخصم!",
            "وفّرت {discount} على طلبك. تستاهل يا {firstName}!",
            "🎉 Discount applied!",
            "You saved {discount} on your order. You deserve it, {firstName}!");

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    private final NotificationType type;
    private final NotificationCategory category;
    private final NotificationSection section;
    private final String titleAr;
    private final String bodyAr;
    private final String titleEn;
    private final String bodyEn;

    NotificationTemplate(NotificationType type, NotificationCategory category, NotificationSection section,
                         String titleAr, String bodyAr, String titleEn, String bodyEn) {
        this.type = type;
        this.category = category;
        this.section = section;
        this.titleAr = titleAr;
        this.bodyAr = bodyAr;
        this.titleEn = titleEn;
        this.bodyEn = bodyEn;
    }

    /**
     * يعوّض المتغيرات. قاعدة Figma: {firstName} عند توفره، وإلا تُحذف المناداة بصياغة طبيعية بدون اسم.
     * أي متغير آخر غير متوفر يُستبدل بنص فارغ بدل ظهور {name} للمستخدم.
     */
    public static String render(String text, Map<String, String> params, boolean arabic) {
        if (text == null) {
            return null;
        }
        String result = text;
        String firstName = params == null ? null : params.get("firstName");
        if (firstName == null || firstName.isBlank()) {
            result = arabic
                    ? result.replaceAll("\\s*يا \\{firstName}", "")
                    : result.replaceAll(",?\\s*\\{firstName}", "");
            result = result.replaceAll("^\\s*([!،,])\\s*", "").trim();
            result = result.replaceAll("\\s+([!،,.])", "$1");
            if (!result.isEmpty()) {
                result = Character.toUpperCase(result.charAt(0)) + result.substring(1);
            }
        }
        Matcher matcher = PLACEHOLDER.matcher(result);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            // قيمة خاصة بالإنجليزية (مثل discountEn = "SAR 30") إن وُجدت، وإلا نفس القيمة
            String value = params == null ? null
                    : !arabic && params.get(matcher.group(1) + "En") != null
                    ? params.get(matcher.group(1) + "En")
                    : params.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : value));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
