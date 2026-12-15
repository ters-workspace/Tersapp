package org.example.tears;

import org.example.tears.DTO.AdminRequestStatusOverrideDto;
import org.example.tears.DTO.AdminPartDto;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Enums.WorkflowStage;
import org.example.tears.Model.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Mapper.PricingRequestMapper;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminRequestManagementTest {

    @Test
    void adminCanOverrideForwardAndBackwardAndBothChangesAreAudited() {
        CarServiceRequest request = request(StaffRequestStatus.NEW);
        CarServiceRequestRepository requests = mock(CarServiceRequestRepository.class);
        RequestStatusHistoryRepository history = mock(RequestStatusHistoryRepository.class);
        RequestNoteRepository notes = mock(RequestNoteRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        SocketService sockets = mock(SocketService.class);
        CarServiceRequestService requestService = mock(CarServiceRequestService.class);
        AdminRequestReportService details = mock(AdminRequestReportService.class);
        when(requests.findByIdForUpdate(17)).thenReturn(Optional.of(request));

        AdminRequestManagementService service = new AdminRequestManagementService(
                requests, history, notes, notifications, sockets, requestService, details,
                mock(VehicleReceivingImageService.class), mock(RealtimeEventService.class));
        User admin = new User();
        admin.setId(99);

        service.overrideStatus(17, override(StaffRequestStatus.DELIVERED, "manual close"), admin);
        assertEquals(StaffRequestStatus.DELIVERED, request.getStaffStatus());
        assertEquals(WorkflowStage.DELIVERED, request.getStage());

        service.overrideStatus(17, override(StaffRequestStatus.NEW, "reopen request"), admin);
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());
        assertEquals(WorkflowStage.ASSIGNED, request.getStage());
        assertEquals(LocalDate.of(2026, 1, 2), request.getAppointmentDate());
        assertEquals(LocalTime.of(9, 30), request.getAppointmentTime());
        verify(history, times(2)).save(any(RequestStatusHistory.class));
        verify(notes, times(2)).save(argThat(note -> note.getNote().contains("Admin 99")));
    }

    @Test
    void adminCanEditPricedPartsOutsideEmployeePartsStage() {
        CarServiceRequest request = request(StaffRequestStatus.DELIVERED);
        RequestPart part = new RequestPart();
        part.setId(8);
        part.setRequest(request);
        part.setPriced(true);
        CarServiceRequestRepository requests = mock(CarServiceRequestRepository.class);
        RequestPartRepository parts = mock(RequestPartRepository.class);
        RequestNoteRepository notes = mock(RequestNoteRepository.class);
        RequestMapper mapper = mock(RequestMapper.class);
        SocketService sockets = mock(SocketService.class);
        PricingRequestMapper pricingMapper = mock(PricingRequestMapper.class);
        when(requests.findByIdForUpdate(17)).thenReturn(Optional.of(request));
        when(parts.findById(8)).thenReturn(Optional.of(part));

        PartsService service = new PartsService(parts, requests, mapper, pricingMapper, sockets, notes,
                mock(RepairCycleService.class), mock(RequestStatusHistoryRepository.class),
                mock(RepairFlowService.class));
        AdminPartDto update = new AdminPartDto();
        update.setName("Oil filter");
        update.setType("PART");
        update.setQuantity(3);
        update.setLaborCost(40);
        update.setFinalPrice(75);
        update.setNotes("Replace the damaged oil filter");

        service.adminUpdatePart(17, 8, update, 99);

        assertEquals(3, part.getQuantity());
        assertEquals(75, part.getFinalPrice());
        assertTrue(part.getPriced());
        assertEquals(StaffRequestStatus.DELIVERED, request.getStaffStatus());
        verify(parts).save(part);
        verify(notes).save(any(RequestNote.class));
    }

    private AdminRequestStatusOverrideDto override(StaffRequestStatus status, String reason) {
        AdminRequestStatusOverrideDto dto = new AdminRequestStatusOverrideDto();
        dto.setStatus(status);
        dto.setReason(reason);
        return dto;
    }

    private CarServiceRequest request(StaffRequestStatus status) {
        User customerUser = new User();
        Customer customer = new Customer();
        customer.setUser(customerUser);
        CarServiceRequest request = new CarServiceRequest();
        request.setId(17);
        request.setOrderNumber("T-17");
        request.setCustomer(customer);
        request.setStaffStatus(status);
        request.setAppointmentDate(LocalDate.of(2026, 1, 2));
        request.setAppointmentTime(LocalTime.of(9, 30));
        Employee technician = new Employee();
        technician.setId(5);
        request.setAssignedTechnician(technician);
        return request;
    }
}
