package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.TicketPriority;
import org.example.tears.Enums.TicketProblemType;
import org.example.tears.Enums.TicketStatus;

import java.time.LocalDateTime;

@Data
public class TicketResponseDto {

    private Integer id;

    private String ticketNumber;

    private String orderNumber;

    private Integer requestId;

    private String carModel;

    private TicketProblemType problemType;

    private TicketPriority priority;

    private TicketStatus status;

    // قرار الإدارة على تذكرة الرجوع: ACCEPTED | REJECTED | null (من وصف التذكرة، دون عمود جديد)
    private String adminDecision;

    private String plateArabic;
    private String plateEnglish;

    private LocalDateTime createdAt;

    // ارتباط اختياري بالتقرير/القطعة
    private Integer reportId;
    private Integer partId;

}