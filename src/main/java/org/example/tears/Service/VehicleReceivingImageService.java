package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.RequestImage;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.RequestImageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.example.tears.Enums.StaffRequestStatus;

import java.time.LocalDateTime;

/**
 * المصدر الوحيد لقواعد صور استلام السيارة:
 * - حفظ كل صورة في معاملة مستقلة حتى لا يؤثر فشل صورة على الصور الأخرى.
 * - احتساب الصور المحفوظة فعليًا فقط (صفوف موجودة في request_image).
 * - شرط الحد الأدنى (5 صور) الذي تستخدمه كل مسارات تغيير الحالة.
 *
 * ملاحظة: عمود uploaded_at_status لصور الاستلام يحمل القيمة RECEIVED بمعنى
 * "صورة مرحلة الاستلام" وليس حالة الطلب لحظة الرفع؛ الصور تُرفع والطلب في حالة NEW.
 * أبقينا هذا الوسم كما هو حتى تبقى الصور القديمة محتسبة دون أي تعديل على البيانات.
 */
@Service
@RequiredArgsConstructor
public class VehicleReceivingImageService {

    public static final int MIN_RECEIVING_IMAGES = 5;
    // 5 صور أساسية إلزامية + 5 صور إضافية اختيارية
    public static final int MAX_EXTRA_RECEIVING_IMAGES = 5;
    public static final int MAX_RECEIVING_IMAGES = MIN_RECEIVING_IMAGES + MAX_EXTRA_RECEIVING_IMAGES;
    public static final String MAX_IMAGES_MESSAGE = "تم الوصول للحد الأقصى للصور الإضافية";
    public static final StaffRequestStatus RECEIVING_IMAGE_TAG = StaffRequestStatus.RECEIVED;

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private final CarServiceRequestRepository requestRepo;
    private final RequestImageRepository imageRepo;
    private final FileStorageService fileStorageService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public RequestImage storeReceivingImage(Integer requestId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException("ملف الصورة فارغ");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ApiException("حجم الصورة لا يجب أن يتجاوز 10MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
            throw new ApiException("يسمح برفع ملفات الصور فقط عند استلام السيارة");
        }
        if (countSavedReceivingImages(requestId) >= MAX_RECEIVING_IMAGES) {
            throw new ApiException(MAX_IMAGES_MESSAGE);
        }

        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        String fileUrl = fileStorageService.saveFile(file, "receipts");
        if (fileUrl == null || fileUrl.isBlank()) {
            throw new ApiException("لم يتم حفظ الصورة");
        }

        RequestImage image = new RequestImage();
        image.setRequest(request);
        image.setImageUrl(fileUrl);
        image.setUploadedAt(LocalDateTime.now());
        image.setVisibleToCustomer(true);
        image.setUploadedAtStatus(RECEIVING_IMAGE_TAG);
        return imageRepo.saveAndFlush(image);
    }

    /** عدد صور الاستلام المحفوظة فعليًا في قاعدة البيانات لهذا الطلب. */
    public long countSavedReceivingImages(Integer requestId) {
        return imageRepo.countByRequest_IdAndUploadedAtStatus(requestId, RECEIVING_IMAGE_TAG);
    }

    public boolean isReceivingComplete(Integer requestId) {
        return countSavedReceivingImages(requestId) >= MIN_RECEIVING_IMAGES;
    }

    /** يرفض أي انتقال يتجاوز الاستلام قبل اكتمال 5 صور محفوظة. */
    public void assertReceivingComplete(Integer requestId, String message) {
        long saved = countSavedReceivingImages(requestId);
        if (saved < MIN_RECEIVING_IMAGES) {
            throw new ApiException(message + " الصور المحفوظة: " + saved + " من " + MIN_RECEIVING_IMAGES);
        }
    }
}
