package org.example.tears.Api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Locale;

/** لغة الاستجابة: lang=en أو Accept-Language يبدأ بـ en → إنجليزي، وغير ذلك عربي (الافتراضي). */
public final class ApiLanguage {

    private ApiLanguage() {
    }

    public static boolean isEnglish(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        return isEnglish(request.getParameter("lang"), request.getHeader("Accept-Language"));
    }

    public static boolean isEnglish(String langParam, String acceptLanguage) {
        if (langParam != null && !langParam.isBlank()) {
            return langParam.trim().toLowerCase(Locale.ROOT).startsWith("en");
        }
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return false;
        }
        // أول لغة مفضلة (en-US,en;q=0.9,ar;q=0.8 → en)
        String first = acceptLanguage.split(",")[0].split(";")[0].trim().toLowerCase(Locale.ROOT);
        return first.startsWith("en");
    }

    /** لغة الطلب الحالي (خارج المتحكمات، مثل خدمات WebSocket تعيد false). */
    public static boolean currentRequestIsEnglish() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            return isEnglish(servlet.getRequest());
        }
        return false;
    }
}
