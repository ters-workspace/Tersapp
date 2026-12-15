package org.example.tears.DTO;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.example.tears.Enums.TicketStatus;

@Data
public class AdminTicketStatusDto {
    @NotNull(message = "الحالة مطلوبة")
    private TicketStatus status;

    // قرار الإدارة على تذكرة «الرجوع إلى مرحلة سابقة» عند إغلاقها (SOLVED): true قبول، false رفض.
    // لا يُخزَّن في عمود جديد: يُضاف إلى وصف التذكرة ويُرسل في الإشعار.
    private Boolean accepted;

    @Size(max = 500, message = "ملاحظة الإدارة لا تتجاوز 500 حرف")
    private String decisionNote;
}
