package org.example.tears.OutDTO;

import lombok.Data;
import org.example.tears.DTO.*;
import org.example.tears.Enums.WarrantyStatus;
import org.example.tears.Enums.PaymentMethod;
import org.example.tears.Enums.PaymentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Data
public class EmployeeRequestDetailsDto {

    private Integer id;
    private String orderNumber;

    private String status;

    private String serviceOption;

    private String customerName;
    private String customerPhone;

    private String carModelName;
    private String carModelNameAr;

    private String plateNumberArabic;
    private String plateNumberEnglish;

    private String address;

    private String locationTitle;
    private Double locationLatitude;
    private Double locationLongitude;
    private String googleMapsUrl;
    private LocalDate appointmentDate;
    private LocalTime appointmentTime;

    // المدينة (شاشة تفاصيل الطلب)
    private String city;

    private List<RequestImageDto> images;
    private List<TimelineItemDto> timeline;
    private List<RequestNoteDTO> notes;
    private List<EmployeeReportCardDto> reports;
    private List<EmployeeRequestActivityDto> activityTimeline;
    private int receivingImagesCount;
    private int minimumReceivingImages = 5;
    private boolean canCompleteReceiving;
    // يمكن رفع صور الاستلام (الحالة NEW أو RECEIVED)
    private boolean canUploadReceivingImages;
    // يمكن بدء الفحص (الحالة RECEIVED واكتملت 5 صور محفوظة)
    private boolean canStartInspection;


    private String problemDescription;

    private LocalDateTime createdAt;

    private Boolean customerSelectedDelivery;

    private LocalDate deliveryDate;
    private LocalTime deliveryTime;
    private String deliveryDay;
    private String deliveryLocation;

    private Boolean customerApproved;

    private boolean initialPaid;
    private boolean finalPaid;
    private PaymentStatus paymentStatus;
    private PaymentMethod paymentMethod;
    private Double originalPrice;
    private Double discount;
    private Double vatAmount;
    private Double initialPaymentAmount;
    private Integer finalPrice;
    private Double remainingAmount;
    private Boolean couponValid;

    private String pricingEmployeeName;
    private String pricingEmployeePhone;

    // ========================
    // إجراءات الطلب (شاشة الفني)
    // ========================

    // هل سجّل الفني قطعاً + عددها
    private boolean partsRegistered;
    private int partsCount;

    // عدد صور الطلب ("عرض جميع الصور (n)")
    private int imagesCount;

    // هل اختار الفني موظف التسعير (قبل الإرسال)
    private boolean pricingEmployeeSelected;

    // تفعيل زر "إرسال القطع للمسعّر"
    private boolean canSendToPricing;

    private Boolean warrantyRequest;
    private WarrantyStatus warrantyStatus;

    private String warrantyDescription;
    private List<WarrantyImageResponseDto> warrantyImages;
    private List< EmployeeWarrantyStatusHistoryDto> warrantyTimeline;

}
