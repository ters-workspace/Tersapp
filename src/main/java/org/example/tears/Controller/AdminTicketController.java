package org.example.tears.Controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.AdminTicketStatusDto;
import org.example.tears.Enums.TicketStatus;
import org.example.tears.Model.User;
import org.example.tears.Service.AuthService;
import org.example.tears.Service.TicketService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** معالجة الإدارة لتذاكر موظف الصيانة (إلى جانب مسار الدعم الحالي /ticket/update/{id}/status). */
@RestController
@RequestMapping("/api/v1/tears/admin/tickets")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminTicketController {

    private final TicketService ticketService;
    private final AuthService authService;

    @GetMapping
    public ApiResponse list(@RequestParam(required = false) TicketStatus status) {
        return new ApiResponse(true, "تم جلب التذاكر", ticketService.adminListTickets(status));
    }

    @GetMapping("/{ticketId}")
    public ApiResponse details(@PathVariable Integer ticketId) {
        return new ApiResponse(true, "تم جلب التذكرة", ticketService.getTicketDetails(ticketId));
    }

    @PutMapping("/{ticketId}/status")
    public ApiResponse updateStatus(@PathVariable Integer ticketId,
                                    @Valid @RequestBody AdminTicketStatusDto dto,
                                    HttpServletRequest request) {
        User admin = authService.getAuthenticatedUser(request);
        return new ApiResponse(true, "تم تحديث حالة التذكرة",
                ticketService.adminUpdateStatus(ticketId, dto, admin));
    }
}
