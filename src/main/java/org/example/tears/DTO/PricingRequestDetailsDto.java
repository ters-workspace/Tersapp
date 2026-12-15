package org.example.tears.DTO;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
@Data
public class PricingRequestDetailsDto {

                private Integer id;
                private String orderNumber;

                private String pricingStatus;
                private String serviceOption;

                // الفني
                private String technicianName;
                private String technicianPhone;

                // السيارة
                private String carModelName;
                private String carModelNameAr;

                private String plateNumberArabic;
                private String plateNumberEnglish;

                // الموقع
                private String address;

                  private LocalDateTime createdAt;


                 // المشكلة
                private String problemDescription;

                private String technicianNote;

                // ملاحظات الفني
                private List<RequestNoteDTO> notes;

                private Boolean reportReady;
                private Integer reportVersion;


                // Timeline
                private List<PricingTimelineDto> timeline;


    private Boolean reportSent;

    private String reportNumber;

    // رفض العميل تقرير التسعير (Tag «تم رفض التقرير»)
    private boolean reportRejected;

    // «نتيجة التقرير من العميل» لشاشة «تم التسعير + جاري الشراء» (محسوبة، لا تُخزَّن):
    // AWAITING_DECISION | PARTIALLY_DECIDED | ALL_APPROVED | ALL_REJECTED | MIXED، وnull قبل إرسال التقرير
    private String customerDecision;

    private String customerDecisionLabel;

    // «إجراءات الطلب»: فاتورة الشراء، تقرير الموافقة، تقرير التسعير
    private java.util.List<PricingDocumentDto> documents = new java.util.ArrayList<>();

    private java.util.List<String> tags = new java.util.ArrayList<>();

}