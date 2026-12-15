package org.example.tears.DTO;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PurchaseSendDto {
    @Size(max = 500)
    private String note;
}
