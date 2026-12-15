package org.example.tears.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class VehicleReceivingUploadResultDto {
    // الصور التي حُفظت في هذه الدفعة
    private int savedCount;
    // الصور التي فشل حفظها في هذه الدفعة (لا تُحتسب)
    private int failedCount;
    // إجمالي صور الاستلام المحفوظة فعليًا للطلب (كل الدفعات)
    private long sessionImageCount;
    private int minimumRequired;
    // اكتملت الصور المطلوبة
    private boolean readyToComplete;
    // حالة الطلب بعد معالجة الدفعة (NEW أو RECEIVED)
    private String staffStatus;
    // سبب فشل كل صورة لم تُحفظ
    private List<String> failures = new ArrayList<>();
}
