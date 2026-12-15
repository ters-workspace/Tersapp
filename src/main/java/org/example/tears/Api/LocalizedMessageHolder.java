package org.example.tears.Api;

/**
 * DTO يحمل رسالة للمستخدم داخل بياناته (مثل نتيجة حساب الكوبون): تُضاف له نفس حقول
 * الرسالة الموحدة وتُترجم تلقائيًا في ApiMessageResponseAdvice دون تغيير الحقول الموجودة.
 */
public interface LocalizedMessageHolder {

    String getMessage();

    void setMessage(String message);

    void setMessageKey(String key);

    void setMessageAr(String ar);

    void setMessageEn(String en);

    default void localizeMessage(boolean english) {
        ApiMessage resolved = ApiMessageCatalog.resolve(getMessage());
        if (resolved == null) {
            return;
        }
        setMessageKey(resolved.key());
        setMessageAr(resolved.ar());
        setMessageEn(resolved.en());
        setMessage(resolved.text(english));
    }
}
