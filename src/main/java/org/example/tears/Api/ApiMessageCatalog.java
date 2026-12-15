package org.example.tears.Api;

import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * كتالوج رسائل API (i18n/api-messages.tsv): KEY، العربي، الإنجليزي، ونص بديل اختياري.
 *
 * يربط أي رسالة موجودة في الكود (عربية أو إنجليزية) بمفتاح ثابت وترجمتها، دون تعديل
 * مئات المواضع التي ترمي ApiException أو تعيد ApiResponse. الرسائل المبنية بمتغيرات
 * ({0}، {1}) تُطابق بنمط، وتُترجم القيم المتغيرة نفسها إن كانت رسائل معروفة.
 */
@Slf4j
public final class ApiMessageCatalog {

    public static final String RESOURCE = "i18n/api-messages.tsv";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");
    private static final Pattern ARABIC = Pattern.compile("[\\u0600-\\u06FF]");

    private record Entry(String key, String ar, String en, List<Pattern> patterns) {
    }

    private static volatile ApiMessageCatalog instance;

    private final Map<String, Entry> byKey = new LinkedHashMap<>();
    private final Map<String, Entry> byText = new HashMap<>();
    private final List<Entry> patterned = new ArrayList<>();

    private ApiMessageCatalog(InputStream in) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] cols = line.split("\t");
                if (cols.length < 3) {
                    continue;
                }
                String ar = unescape(cols[1]);
                String en = unescape(cols[2]);
                String alias = cols.length > 3 ? unescape(cols[3]) : null;
                List<Pattern> patterns = new ArrayList<>();
                for (String text : alias == null ? List.of(ar, en) : List.of(ar, en, alias)) {
                    if (PLACEHOLDER.matcher(text).find()) {
                        patterns.add(toPattern(text));
                    }
                }
                Entry entry = new Entry(cols[0], ar, en, patterns);
                byKey.putIfAbsent(entry.key(), entry);
                byText.putIfAbsent(normalize(ar), entry);
                byText.putIfAbsent(normalize(en), entry);
                if (alias != null) {
                    byText.putIfAbsent(normalize(alias), entry);
                }
                if (!patterns.isEmpty()) {
                    patterned.add(entry);
                }
            }
        }
    }

    public static ApiMessageCatalog get() {
        ApiMessageCatalog local = instance;
        if (local == null) {
            synchronized (ApiMessageCatalog.class) {
                local = instance;
                if (local == null) {
                    local = load();
                    instance = local;
                }
            }
        }
        return local;
    }

    private static ApiMessageCatalog load() {
        try (InputStream in = ApiMessageCatalog.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                log.error("API messages catalog {} not found; messages stay untranslated", RESOURCE);
                return new ApiMessageCatalog(InputStream.nullInputStream());
            }
            return new ApiMessageCatalog(in);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + RESOURCE, e);
        }
    }

    /** رسالة بمفتاحها (للرسائل الجديدة المعرّفة بمفتاح). */
    public static ApiMessage byKey(String key, Object... args) {
        Entry entry = get().byKey.get(key);
        if (entry == null) {
            return new ApiMessage(key, null, key);
        }
        return new ApiMessage(entry.key(), format(entry.ar(), args, false), format(entry.en(), args, true));
    }

    public static boolean hasKey(String key) {
        return get().byKey.containsKey(key);
    }

    /** يحدد المفتاح والترجمتين لنص رسالة كما كُتب في الكود. لا يعيد null لنص غير فارغ. */
    public static ApiMessage resolve(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        ApiMessageCatalog catalog = get();
        Entry exact = catalog.byText.get(normalize(text));
        if (exact != null) {
            return new ApiMessage(exact.key(), exact.ar(), exact.en());
        }
        String stripped = stripDecoration(text);
        for (Entry entry : catalog.patterned) {
            for (Pattern pattern : entry.patterns()) {
                Matcher m = pattern.matcher(stripped);
                if (m.matches()) {
                    String[] args = new String[m.groupCount()];
                    for (int i = 0; i < args.length; i++) {
                        args[i] = m.group(i + 1);
                    }
                    return new ApiMessage(entry.key(), format(entry.ar(), args, false), format(entry.en(), args, true));
                }
            }
        }
        // رسالة غير مسجلة: مفتاح ثابت مشتق من النص، والنص كما هو في لغته
        boolean arabic = ARABIC.matcher(text).find();
        return new ApiMessage(unmappedKey(text), arabic ? stripped : null, arabic ? null : stripped);
    }

    /** هل النص مسجل في الكتالوج (مطابقة مباشرة أو بنمط)؟ */
    public static boolean isKnown(String text) {
        ApiMessage message = resolve(text);
        return message != null && !message.key().startsWith("UNMAPPED_");
    }

    static String unmappedKey(String text) {
        CRC32 crc = new CRC32();
        crc.update(stripDecoration(text).getBytes(StandardCharsets.UTF_8));
        return String.format("UNMAPPED_%08X", crc.getValue());
    }

    private static String format(String template, Object[] args, boolean english) {
        if (template == null || args == null || args.length == 0) {
            return template;
        }
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            int index = Integer.parseInt(m.group(1));
            String value = index < args.length && args[index] != null ? String.valueOf(args[index]) : "";
            // قيمة متغيرة هي نفسها رسالة معروفة (مثل بداية رسالة مركبة) تُترجم أيضًا
            Entry nested = value.isBlank() ? null : get().byText.get(normalize(value));
            if (nested != null) {
                value = english ? nested.en() : nested.ar();
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static Pattern toPattern(String template) {
        Matcher m = PLACEHOLDER.matcher(stripDecoration(template));
        StringBuilder regex = new StringBuilder();
        int last = 0;
        String source = stripDecoration(template);
        while (m.find()) {
            regex.append(Pattern.quote(source.substring(last, m.start()))).append("(.+?)");
            last = m.end();
        }
        regex.append(Pattern.quote(source.substring(last)));
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    private static String stripDecoration(String text) {
        return text.replaceAll("^[\\s✅❌]+", "").trim();
    }

    private static String normalize(String text) {
        String stripped = stripDecoration(text);
        return ARABIC.matcher(stripped).find() ? stripped : stripped.toLowerCase(Locale.ROOT);
    }

    private static String unescape(String text) {
        return text.replace("\\n", "\n");
    }
}
