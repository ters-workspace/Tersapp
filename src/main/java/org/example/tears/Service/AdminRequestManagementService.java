package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.AdminRequestStatusOverrideDto;
import org.example.tears.Enums.*;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.RequestStatusHistory;
import org.example.tears.Model.RequestNote;
import org.example.tears.Model.User;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.RequestNoteRepository;
import org.example.tears.Repository.RequestStatusHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AdminRequestManagementService {
    private final CarServiceRequestRepository requestRepository;
    private final RequestStatusHistoryRepository historyRepository;
    private final RequestNoteRepository noteRepository;
    private final NotificationService notificationService;
    private final SocketService socketService;
    private final CarServiceRequestService requestService;
    private final AdminRequestReportService adminRequestReportService;
    private final VehicleReceivingImageService receivingImageService;
    private final RealtimeEventService realtimeEvents;

    @Transactional
    public void overrideStatus(Integer requestId, AdminRequestStatusOverrideDto dto, User admin) {
        CarServiceRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        StaffRequestStatus previous = request.getStaffStatus();
        StaffRequestStatus next = dto.getStatus();

        // «جاري شراء القطع» تُدخل فقط بإرسال موظف الصيانة للشراء (تُنشأ مهمة شراء مرتبطة بالتقرير)
        if (next == StaffRequestStatus.PURCHASING && previous != StaffRequestStatus.PURCHASING) {
            throw new ApiException("لا يمكن تعيين «جاري شراء القطع» إداريًا؛ تتم عبر إرسال موظف الصيانة القطع للشراء");
        }

        // حتى التعديل الإداري لا يتجاوز شرط صور الاستلام: الخروج من NEW يتطلب 5 صور محفوظة.
        if (previous == StaffRequestStatus.NEW && next != null && next != StaffRequestStatus.NEW) {
            receivingImageService.assertReceivingComplete(requestId,
                    "لا يمكن تجاوز مرحلة الاستلام قبل اكتمال صور استلام السيارة.");
        }

        request.setStaffStatus(next);
        request.setCustomerStatus(customerStatus(next));
        request.setStage(workflowStage(next, request));
        request.setLastUpdated(LocalDateTime.now());
        requestRepository.save(request);

        RequestStatusHistory history = new RequestStatusHistory();
        history.setRequest(request);
        history.setStaffStatus(next);
        history.setCustomerStatus(request.getCustomerStatus());
        history.setPricingStatus(request.getPricingStatus());
        history.setChangedBy(admin.getId());
        history.setChangedAt(LocalDateTime.now());
        historyRepository.save(history);

        RequestNote auditNote = new RequestNote();
        auditNote.setRequest(request);
        auditNote.setRequestStatus(next);
        auditNote.setType(RequestNoteType.ADMIN);
        auditNote.setCreatedAt(LocalDateTime.now());
        auditNote.setNote("Admin " + admin.getId() + " overrode status " + previous
                + " → " + next + ". Reason: " + dto.getReason().trim());
        noteRepository.save(auditNote);

        socketService.send("/topic/current-orders/" + request.getCustomer().getUser().getId(),
                requestService.toCurrentDto(request));
        socketService.send("/topic/request/" + requestId, requestService.toDetailsDto(request));
        socketService.send("/topic/employee-request-details/" + requestId,
                adminRequestReportService.getRequestDetails(requestId));
        realtimeEvents.requestStatusChanged(request);
        notificationService.sendForRequest(request.getCustomer().getUser(),
                NotificationType.REQUEST_STATUS_CHANGED, NotificationCategory.REQUEST, request,
                "تم تحديث حالة الطلب إدارياً", "تم تحديث حالة طلبك رقم #" + request.getOrderNumber(),
                "Request status updated", "The status of your request #" + request.getOrderNumber()
                        + " was updated by the administration.",
                "ADMIN_STATUS:" + requestId + ":" + next + ":" + history.getId());
    }

    private CustomerRequestStatus customerStatus(StaffRequestStatus status) {
        return switch (status) {
            case NEW -> CustomerRequestStatus.REQUEST_CREATED;
            case RECEIVED -> CustomerRequestStatus.CAR_RECEIVED;
            case INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING -> CustomerRequestStatus.CAR_INSPECTION;
            case REPORT_WRITING -> CustomerRequestStatus.WAITING_APPROVAL;
            case PURCHASING, REPAIRING -> CustomerRequestStatus.UNDER_REPAIR;
            case DELIVERY_IN_PROGRESS -> CustomerRequestStatus.READY_FOR_DELIVERY;
            case DELIVERED -> CustomerRequestStatus.DELIVERED;
        };
    }

    private WorkflowStage workflowStage(StaffRequestStatus status, CarServiceRequest request) {
        return switch (status) {
            case NEW -> request.getAssignedTechnician() == null
                    ? WorkflowStage.NEW_REQUEST : WorkflowStage.ASSIGNED;
            case RECEIVED -> WorkflowStage.RECEIVED;
            case INSPECTION_IN_PROGRESS -> WorkflowStage.INSPECTION_IN_PROGRESS;
            case TESTING -> WorkflowStage.TESTING;
            case PARTS_REGISTERING -> WorkflowStage.PARTS_REGISTERING;
            case PRICING -> WorkflowStage.PRICING;
            case REPORT_WRITING -> WorkflowStage.WAITING_APPROVAL;
            case PURCHASING, REPAIRING -> WorkflowStage.REPAIRING;
            case DELIVERY_IN_PROGRESS -> WorkflowStage.READY;
            case DELIVERED -> WorkflowStage.DELIVERED;
        };
    }
}
