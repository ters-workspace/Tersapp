package org.example.tears.Api;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * الشكل الحالي محفوظ (success, message, data, token). أضيفت حقول الرسالة الموحدة
 * (messageKey, messageAr, messageEn) وتُملأ تلقائيًا في ApiMessageResponseAdvice؛
 * و message نفسها تصبح بلغة الطلب (العربية افتراضيًا).
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@NoArgsConstructor
public class ApiResponse {

    private boolean success;
    private String message;
    private String messageKey;
    private String messageAr;
    private String messageEn;
    private Object data;
    private String token;


    public ApiResponse(boolean success, String message) {
        this.success =success;
        this.message = message;
    }

    public ApiResponse(boolean success, Object data) {
        this.success = success;
        this.data = data;
    }

    public ApiResponse(boolean success, String message, Object data) {
        this.success = success;
        this.message = message;
        this.data = data;
    }

    public ApiResponse(boolean success, String message, String token) {
        this.success = success;
        this.message = message;
        this.token = token;
    }

    /** استجابة برسالة معرّفة بمفتاح ثابت من الكتالوج. */
    public static ApiResponse ofKey(boolean success, String key, Object... args) {
        ApiResponse response = new ApiResponse();
        response.setSuccess(success);
        response.apply(ApiMessageCatalog.byKey(key, args), false);
        return response;
    }

    /** يملأ حقول الرسالة الموحدة ويجعل message بلغة الطلب. */
    public ApiResponse localize(boolean english) {
        if (messageKey != null && (messageAr != null || messageEn != null)) {
            message = english ? (messageEn != null ? messageEn : messageAr)
                    : (messageAr != null ? messageAr : messageEn);
            return this;
        }
        if (message == null) {
            return this;
        }
        return apply(ApiMessageCatalog.resolve(message), english);
    }

    private ApiResponse apply(ApiMessage resolved, boolean english) {
        if (resolved == null) {
            return this;
        }
        messageKey = resolved.key();
        messageAr = resolved.ar();
        messageEn = resolved.en();
        message = resolved.text(english);
        return this;
    }
}
