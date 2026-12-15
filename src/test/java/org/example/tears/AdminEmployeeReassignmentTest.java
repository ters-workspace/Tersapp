package org.example.tears;

import org.example.tears.Enums.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AdminEmployeeReassignmentTest {
    @Test
    void adminCanReassignPricingEmployeeWithoutResettingWorkflowStage() {
        CarServiceRequest request = new CarServiceRequest();
        request.setId(20);
        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        request.setCustomerStatus(CustomerRequestStatus.UNDER_REPAIR);
        Customer customer = new Customer();
        User customerUser = new User();
        customer.setUser(customerUser);
        request.setCustomer(customer);

        User pricingUser = new User();
        pricingUser.setStatus(UserStatus.ACTIVE);
        Employee pricingEmployee = new Employee();
        pricingEmployee.setId(12);
        pricingEmployee.setEmployeeRole(EmployeeRole.PRICING);
        pricingEmployee.setUser(pricingUser);

        CarServiceRequestRepository requests = mock(CarServiceRequestRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        SocketService sockets = mock(SocketService.class);
        CarServiceRequestService requestService = mock(CarServiceRequestService.class);
        RequestQueryService queryService = mock(RequestQueryService.class);
        RequestMapper mapper = mock(RequestMapper.class);
        RequestNoteRepository notes = mock(RequestNoteRepository.class);
        RequestStatusHistoryRepository history = mock(RequestStatusHistoryRepository.class);
        when(requests.findByIdForUpdate(20)).thenReturn(Optional.of(request));
        when(employees.findById(12)).thenReturn(Optional.of(pricingEmployee));

        AssignmentService service = new AssignmentService(requests, notifications, sockets,
                requestService, queryService, mapper, employees, notes, history, mock(RealtimeEventService.class));
        service.adminReassign(20, 12, 99, EmployeeRole.PRICING, "coverage change");

        assertEquals(pricingEmployee, request.getAssignedPricingEmployee());
        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        verify(history).save(any(RequestStatusHistory.class));
        verify(notes).save(argThat(note -> note.getType() == RequestNoteType.ADMIN));
    }
}
