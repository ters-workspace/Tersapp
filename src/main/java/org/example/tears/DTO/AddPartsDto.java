package org.example.tears.DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class AddPartsDto {

    // وصف المشكلة: إجباري في أول إضافة فقط (يتحقق منه PartsService)،
    // وبعدها اختياري. إذا أُرسل يجب أن يكون من 10 إلى 250 حرف.
    @Size(min = 10, max = 250,
            message = "الملاحظة العامة يجب أن تكون من 10 إلى 250 حرف")
    private String generalNote;

    @NotEmpty(message = "يجب إضافة قطعة واحدة على الأقل")
    @Valid
    private List<PartDto> parts;
}