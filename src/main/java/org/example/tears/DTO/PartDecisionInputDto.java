package org.example.tears.DTO;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.example.tears.Enums.PartDecision;

// قرار العميل على قطعة: APPROVED أو REJECTED (لا أسعار من الواجهة)
@Data
public class PartDecisionInputDto {
    // مطلوب في القرارات المجمّعة فقط؛ في مسار القطعة الواحدة يؤخذ من الرابط
    private Integer partId;

    @NotNull(message = "القرار مطلوب")
    private PartDecision decision;

    @Size(max = 500, message = "الملاحظة لا تتجاوز 500 حرف")
    private String note;
}
