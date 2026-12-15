package org.example.tears.DTO;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RejectReportDto {

    @Size(max = 500, message = "ملاحظة العميل لا تتجاوز 500 حرف")
    private String customerNote;
}
