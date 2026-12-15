package org.example.tears.Service;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.example.tears.Enums.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Employee;
import org.example.tears.Model.User;
import org.example.tears.Model.RequestNote;
import org.example.tears.Model.RequestStatusHistory;
import org.example.tears.Repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AssignmentService {

    private final CarServiceRequestRepository requestRepo;
    private final NotificationService notificationService;
    private final SocketService socketService;
    private final CarServiceRequestService carServiceRequestService;
    private final RequestQueryService requestQueryService;
    private final RequestMapper requestMapper;


    private final EmployeeRepository employeeRepo;
    private final RequestNoteRepository noteRepo;
    private final RequestStatusHistoryRepository historyRepo;
    private final RealtimeEventService realtimeEvents;

    @Transactional
    public void assign(Integer requestId, Integer employeeId) {

        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow();

        Employee employee = employeeRepo.findById(employeeId)
                .orElseThrow();

        // 🔥 1. ربط الموظف
        request.setAssignedTechnician(employee);

        // 🔥 2. تغيير الحالة (مهم جدًا)
        request.setStaffStatus(StaffRequestStatus.NEW);

        request.setStage(WorkflowStage.ASSIGNED);

        request.setLastUpdated(LocalDateTime.now());

        requestRepo.save(request);

        notifyCustomerAboutTechnician(request, employee);

        socketService.send(
                "/topic/current-orders/" +
                        request.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(request)
        );
        Employee assignedTechnician =
                request.getAssignedTechnician();

        if (assignedTechnician != null &&
                assignedTechnician.getUser() != null) {

            socketService.send(
                    "/topic/employee-requests/" +
                            assignedTechnician.getUser().getId(),

                    requestQueryService.getMyRequests(
                            assignedTechnician,
                            null,
                            "ALL"
                    )
            );
            socketService.send(
                    "/topic/employee-request-details/" +
                            request.getId(),

                    requestMapper.toEmployeeDetailsDto(request)
            );
        }

        socketService.send(
                "/topic/employee-request-count/" +
                        employee.getUser().getId(),
                requestQueryService.getMyNewRequestsCount(employee)
        );

        notificationService.sendForRequest(
                assignedTechnician.getUser(),
                NotificationType.REQUEST_ASSIGNED,
                NotificationCategory.REQUEST,
                request,
                "تم إسناد طلب جديد لك",
                "تم إسناد الطلب رقم #" + NotificationService.orderRef(request)
                        + " لك، يمكنك الآن متابعة الطلب.",
                "New request assigned to you",
                "Request #" + NotificationService.orderRef(request)
                        + " has been assigned to you. You can now follow it up.",
                "ASSIGNED:" + request.getId() + ":" + assignedTechnician.getId()
        );
    }

    @Transactional
    public void adminReassign(Integer requestId, Integer employeeId, Integer adminId,
                              EmployeeRole requiredRole, String reason) {
        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new org.example.tears.Api.ApiException("الطلب غير موجود"));
        Employee employee = employeeRepo.findById(employeeId)
                .orElseThrow(() -> new org.example.tears.Api.ApiException("الموظف غير موجود"));
        if (employee.getEmployeeRole() != requiredRole
                || employee.getUser() == null
                || employee.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new org.example.tears.Api.ApiException("الموظف غير نشط أو لا يملك الدور المطلوب");
        }
        if (requiredRole == EmployeeRole.TECHNICIAN) {
            Employee previousTechnician = request.getAssignedTechnician();
            request.setAssignedTechnician(employee);
            notifyCustomerAboutTechnician(request, employee);
            if (request.getCurrentEmployee() != null
                    && previousTechnician != null
                    && request.getCurrentEmployee().getId().equals(previousTechnician.getId())) {
                request.setCurrentEmployee(employee);
            }
        } else {
            request.setAssignedPricingEmployee(employee);
            request.setSelectedPricingEmployee(null);
            if (request.getStaffStatus() == StaffRequestStatus.PRICING) {
                request.setCurrentEmployee(employee);
            }
        }
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);

        RequestStatusHistory history = new RequestStatusHistory();
        history.setRequest(request);
        history.setStaffStatus(request.getStaffStatus());
        history.setCustomerStatus(request.getCustomerStatus());
        history.setPricingStatus(request.getPricingStatus());
        history.setChangedBy(adminId);
        history.setChangedAt(LocalDateTime.now());
        historyRepo.save(history);

        RequestNote note = new RequestNote();
        note.setRequest(request);
        note.setRequestStatus(request.getStaffStatus());
        note.setType(org.example.tears.Enums.RequestNoteType.ADMIN);
        note.setCreatedAt(LocalDateTime.now());
        note.setNote("Admin " + adminId + " assigned " + requiredRole + " employee "
                + employeeId + ". Reason: " + reason.trim());
        noteRepo.save(note);

        if (employee.getUser() != null) {
            notificationService.sendForRequest(employee.getUser(), NotificationType.REQUEST_ASSIGNED,
                    NotificationCategory.REQUEST, request, "تم إسناد طلب إليك",
                    "تم إسناد الطلب رقم #" + request.getOrderNumber() + " إليك.",
                    "Request assigned to you",
                    "Request #" + request.getOrderNumber() + " has been assigned to you.",
                    "ASSIGNED:" + request.getId() + ":" + employee.getId());
            socketService.send("/topic/employee-request-details/" + request.getId(),
                    requestMapper.toEmployeeDetailsDto(request));
        }
        socketService.send("/topic/current-orders/" + request.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(request));
    }

    /** «لقينا لك المختص!» للعميل، مرة واحدة لكل فني على نفس الطلب. */
    private void notifyCustomerAboutTechnician(CarServiceRequest request, Employee technician) {
        realtimeEvents.technicianAssigned(request, technician);
        if (technician == null || technician.getUser() == null || request.getId() == null) {
            return;
        }
        User user = technician.getUser();
        String providerName = user.getFullNameAr() != null && !user.getFullNameAr().isBlank()
                ? user.getFullNameAr() : user.getFullName();
        notificationService.notifyRequestCustomer(request, NotificationTemplate.PROVIDER_ASSIGNED,
                java.util.Map.of("providerName", providerName == null ? "المختص" : providerName),
                "PROVIDER_ASSIGNED:" + request.getId() + ":" + technician.getId());
    }

}
