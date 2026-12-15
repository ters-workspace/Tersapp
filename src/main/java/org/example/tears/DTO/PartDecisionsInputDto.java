package org.example.tears.DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class PartDecisionsInputDto {
    @NotEmpty(message = "يجب إرسال قرار واحد على الأقل")
    private List<@Valid PartDecisionInputDto> decisions;
}
