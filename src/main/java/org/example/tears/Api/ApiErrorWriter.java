package org.example.tears.Api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * أخطاء طبقة الأمان (قبل وصول الطلب للمتحكمات): نفس الحقل السابق "error" للتوافق،
 * مع الرسالة الموحدة (message, messageKey, messageAr, messageEn) بلغة الطلب.
 */
public final class ApiErrorWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ApiErrorWriter() {
    }

    public static void write(HttpServletRequest request, HttpServletResponse response,
                             int status, String error) throws IOException {
        ApiMessage message = ApiMessageCatalog.byKey(error);
        boolean english = ApiLanguage.isEnglish(request);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", error);
        body.put("message", message.text(english));
        body.put("messageKey", message.key());
        body.put("messageAr", message.ar());
        body.put("messageEn", message.en());
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(MAPPER.writeValueAsString(body));
    }
}
