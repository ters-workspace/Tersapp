package org.example.tears.DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.example.tears.Enums.TicketPriority;
import org.example.tears.Enums.TicketProblemType;

@Data
public class CreateTicketDto {

        @NotNull(message = "رقم الطلب مطلوب")
        private Integer requestId;

        @NotNull(message = "نوع المشكلة مطلوب")
        private TicketProblemType problemType;

        @NotNull(message = "الأولوية مطلوبة")
        private TicketPriority priority;

        @NotBlank(message = "الوصف مطلوب")
        @Size(max = 1000)
        private String description;

        // اختياري: التقرير أو القطعة المعنية (يجب أن يتبعا نفس الطلب)
        private Integer reportId;

        private Integer partId;

        // لتذكرة «الرجوع إلى مرحلة سابقة» (STAGE_ROLLBACK) فقط، وإلزاميان لهذا النوع.
        // لا يُخزَّنان في أعمدة جديدة: يُضافان إلى وصف التذكرة، وتنقل الإدارة الطلب يدويًا.
        private org.example.tears.Enums.StaffRequestStatus targetStage;

        @Size(max = 500, message = "سبب الرجوع لا يتجاوز 500 حرف")
        private String rollbackReason;
    }
