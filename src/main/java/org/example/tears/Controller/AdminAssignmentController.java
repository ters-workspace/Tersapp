package org.example.tears.Controller;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.AdminEmployeeAssignmentDto;
import org.example.tears.Enums.EmployeeRole;
import org.example.tears.Model.User;
import org.example.tears.Service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.tears.Service.AssignmentService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tears/admin/assignments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminAssignmentController {

        private final AssignmentService assignmentService;
        private final AuthService authService;
            // -----------------------
            // إسناد يدوي
            // -----------------------
            @PostMapping("/{requestId}/{employeeId}")
            public ApiResponse assign(
                    @PathVariable Integer requestId,
                    @PathVariable Integer employeeId) {

                assignmentService.assign(requestId, employeeId);
                return new ApiResponse(true,"تم إسناد الطلب بنجاح");
            }



            @PostMapping("/test/{requestId}/{employeeId}")
            public ApiResponse assignTest(
                    @PathVariable Integer requestId,
                    @PathVariable Integer employeeId) {

                assignmentService.assign(requestId, employeeId);
                return new ApiResponse(true,"تم إسناد الطلب بنجاح (Test Mode)");
            }

        @PutMapping("/{requestId}/technician")
        public ApiResponse reassignTechnician(@PathVariable Integer requestId,
                                               @Valid @RequestBody AdminEmployeeAssignmentDto dto,
                                               HttpServletRequest request) {
            User admin = authService.getAuthenticatedUser(request);
            assignmentService.adminReassign(requestId, dto.getEmployeeId(), admin.getId(),
                    EmployeeRole.TECHNICIAN, dto.getReason());
            return new ApiResponse(true, "تم تحديث الموظف المسؤول");
        }

        @PutMapping("/{requestId}/pricing-employee")
        public ApiResponse reassignPricingEmployee(@PathVariable Integer requestId,
                                                   @Valid @RequestBody AdminEmployeeAssignmentDto dto,
                                                   HttpServletRequest request) {
            User admin = authService.getAuthenticatedUser(request);
            assignmentService.adminReassign(requestId, dto.getEmployeeId(), admin.getId(),
                    EmployeeRole.PRICING, dto.getReason());
            return new ApiResponse(true, "تم تحديث موظف التسعير");
        }
}
