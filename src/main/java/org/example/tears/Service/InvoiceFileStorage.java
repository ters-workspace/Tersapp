package org.example.tears.Service;

import org.example.tears.Api.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * تخزين ملفات الفواتير في مجلد خاص (افتراضيًا private-uploads/) لا يقدّمه أي Resource Handler
 * ولا يقع تحت /uploads/** العام. القراءة فقط عبر InvoiceService بعد التحقق من الصلاحية.
 */
@Service
public class InvoiceFileStorage {

    public static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final Map<String, String> ALLOWED = Map.of(
            "application/pdf", ".pdf",
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private final Path root;

    public InvoiceFileStorage(@Value("${tears.private-storage.dir:private-uploads}") String dir) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
    }

    public record StoredFile(String storageKey, String sha256, long size, String contentType,
                             String originalName) {}

    public record Checked(byte[] bytes, String sha256, String contentType, String extension) {}

    /** يتحقق من الملف ويحسب البصمة دون حفظه. */
    public Checked check(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException("ملف الفاتورة مطلوب");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException("حجم الفاتورة يتجاوز 10 ميجابايت");
        }
        String contentType = file.getContentType() == null ? ""
                : file.getContentType().toLowerCase(Locale.ROOT).split(";")[0].trim();
        String extension = ALLOWED.get(contentType);
        if (extension == null) {
            throw new ApiException("نوع الفاتورة غير مدعوم؛ المسموح PDF أو JPG أو PNG أو WEBP");
        }
        try {
            byte[] bytes = file.getBytes();
            return new Checked(bytes, sha256(bytes), contentType, extension);
        } catch (IOException e) {
            throw new ApiException("تعذر قراءة ملف الفاتورة");
        }
    }

    public StoredFile store(Checked checked, Integer requestId, String originalName) {
        String key = "invoices/" + requestId + "/" + UUID.randomUUID() + checked.extension();
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, checked.bytes());
        } catch (IOException e) {
            throw new ApiException("تعذر حفظ ملف الفاتورة");
        }
        return new StoredFile(key, checked.sha256(), checked.bytes().length, checked.contentType(),
                originalName);
    }

    public byte[] load(String storageKey) {
        try {
            return Files.readAllBytes(resolve(storageKey));
        } catch (IOException e) {
            throw new ApiException("ملف الفاتورة غير موجود");
        }
    }

    /** حذف ملف لم يُحفظ له سجل (فشل الحفظ أو تراجع المعاملة). لا يرمي استثناء. */
    public void deleteQuietly(String storageKey) {
        if (storageKey == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (Exception ignored) {
            // الملف اليتيم لا يمنع إرجاع الخطأ الأصلي للمستخدم
        }
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new ApiException("مسار ملف غير صالح");
        }
        return path;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
