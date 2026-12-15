package org.example.tears.Api;

/**
 * رسالة API موحدة: مفتاح ثابت للواجهة + النص العربي والإنجليزي.
 * العربية هي الافتراضية؛ الإنجليزية عند طلبها (Accept-Language: en أو lang=en).
 */
public record ApiMessage(String key, String ar, String en) {

    public String text(boolean english) {
        if (english) {
            return en != null ? en : ar;
        }
        return ar != null ? ar : en;
    }
}
