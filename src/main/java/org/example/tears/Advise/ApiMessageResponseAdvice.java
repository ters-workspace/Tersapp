package org.example.tears.Advise;

import jakarta.servlet.http.HttpServletRequest;
import org.example.tears.Api.ApiLanguage;
import org.example.tears.Api.ApiMessage;
import org.example.tears.Api.ApiMessageCatalog;
import org.example.tears.Api.ApiResponse;
import org.example.tears.Api.LocalizedMessageHolder;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * توحيد رسائل API في كل الاستجابات (النجاح والأخطاء): يضيف messageKey و messageAr و messageEn
 * ويجعل message بلغة الطلب (العربية افتراضيًا، والإنجليزية بـ Accept-Language: en أو lang=en).
 * لا يغيّر الحقول الموجودة ولا أكواد HTTP.
 */
@ControllerAdvice
public class ApiMessageResponseAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body == null) {
            return null;
        }
        boolean english = request instanceof ServletServerHttpRequest servlet
                ? ApiLanguage.isEnglish(servlet.getServletRequest())
                : ApiLanguage.isEnglish(null, request.getHeaders().getFirst("Accept-Language"));
        return localize(body, english);
    }

    static Object localize(Object body, boolean english) {
        if (body instanceof ApiResponse apiResponse) {
            apiResponse.localize(english);
            if (apiResponse.getData() instanceof LocalizedMessageHolder holder) {
                holder.localizeMessage(english);
            }
            return apiResponse;
        }
        if (body instanceof LocalizedMessageHolder holder) {
            holder.localizeMessage(english);
            return body;
        }
        if (body instanceof Map<?, ?> map && map.get("message") instanceof String text && map.containsKey("success")) {
            return localizeMap(map, text, english);
        }
        return body;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> localizeMap(Map<?, ?> map, String text, boolean english) {
        Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) map);
        ApiMessage resolved = copy.get("messageKey") instanceof String key && ApiMessageCatalog.hasKey(key)
                ? ApiMessageCatalog.byKey(key)
                : ApiMessageCatalog.resolve(text);
        if (resolved != null) {
            copy.put("message", resolved.text(english));
            copy.put("messageKey", resolved.key());
            copy.put("messageAr", resolved.ar());
            copy.put("messageEn", resolved.en());
        }
        return copy;
    }

    /** لنفس منطق اللغة خارج MVC (مثل فلاتر الأمان). */
    public static boolean english(HttpServletRequest request) {
        return ApiLanguage.isEnglish(request);
    }
}
