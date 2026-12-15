package org.example.tears.Service;

import org.example.tears.Api.ApiException;
import org.example.tears.Enums.EmployeeRole;
import org.example.tears.Enums.ReportVersionType;
import org.example.tears.Enums.ServiceOption;
import org.example.tears.Model.Car;
import org.example.tears.Model.CarModel;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Customer;
import org.example.tears.Model.Employee;
import org.example.tears.Model.RequestReport;
import org.example.tears.Model.User;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.RequestApprovalRepository;
import org.example.tears.Repository.RequestNoteRepository;
import org.example.tears.Repository.RequestPartRepository;
import org.example.tears.Repository.RequestReportRepository;
import org.example.tears.Repository.RequestStatusHistoryRepository;
import org.example.tears.Mapper.PricingRequestMapper;
import org.example.tears.Mapper.RequestMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestPricingServiceReportAccessTest {

    @Mock CarServiceRequestRepository requestRepo;
    @Mock RequestPartRepository partRepo;
    @Mock RequestStatusHistoryRepository historyRepo;
    @Mock NotificationService notificationService;
    @Mock RequestReportRepository reportRepo;
    @Mock RequestNoteRepository noteRepo;
    @Mock RequestApprovalRepository approvalRepo;
    @Mock SocketService socketService;
    @Mock CarServiceRequestService carServiceRequestService;
    @Mock PricingRequestMapper pricingRequestMapper;
    @Mock RequestMapper requestMapper;

    @InjectMocks RequestPricingService service;

    @Test
    void assignedTechnicianCanAccessLegacyLatestReport() {
        Employee technician = employee(10, EmployeeRole.TECHNICIAN);
        CarServiceRequest request = request(5);
        request.setAssignedTechnician(technician);
        RequestReport report = report(request, employee(20, EmployeeRole.PRICING));
        when(requestRepo.findById(5)).thenReturn(Optional.of(request));
        when(reportRepo.findByRequest_IdAndLatestTrue(5)).thenReturn(Optional.of(report));

        assertSame(report, service.getAccessibleReport(5, technician));
    }

    @Test
    void unassignedTechnicianCannotAccessLegacyReportByRequestId() {
        Employee other = employee(11, EmployeeRole.TECHNICIAN);
        CarServiceRequest request = request(5);
        request.setAssignedTechnician(employee(10, EmployeeRole.TECHNICIAN));
        RequestReport report = report(request, employee(20, EmployeeRole.PRICING));
        when(requestRepo.findById(5)).thenReturn(Optional.of(request));
        when(reportRepo.findByRequest_IdAndLatestTrue(5)).thenReturn(Optional.of(report));

        assertThrows(ApiException.class, () -> service.getAccessibleReport(5, other));
    }

    @Test
    void reportAuthorPermissionIsRetainedForTechnician() {
        Employee author = employee(11, EmployeeRole.TECHNICIAN);
        CarServiceRequest request = request(5);
        request.setAssignedTechnician(employee(10, EmployeeRole.TECHNICIAN));
        RequestReport report = report(request, author);
        when(requestRepo.findById(5)).thenReturn(Optional.of(request));
        when(reportRepo.findByRequest_IdAndLatestTrue(5)).thenReturn(Optional.of(report));

        assertSame(report, service.getAccessibleReport(5, author));
    }

    @Test
    void pricingEmployeeMustBeAssignedAndMustHaveAuthoredPricingReport() {
        Employee pricing = employee(20, EmployeeRole.PRICING);
        CarServiceRequest request = request(5);
        request.setAssignedPricingEmployee(pricing);
        RequestReport ownReport = report(request, pricing);
        when(requestRepo.findById(5)).thenReturn(Optional.of(request));
        when(reportRepo.findTopByRequest_IdAndCreatedBy_IdAndVersionTypeOrderByVersionDesc(
                5, 20, ReportVersionType.PRICING)).thenReturn(Optional.of(ownReport));

        assertSame(ownReport, service.getAccessibleReport(5, pricing));

        request.setAssignedPricingEmployee(employee(21, EmployeeRole.PRICING));
        assertThrows(ApiException.class, () -> service.getAccessibleReport(5, pricing));
    }

    @Test
    void employeeCannotAccessReportByReportIdWithoutRequestAssignment() {
        Employee other = employee(11, EmployeeRole.TECHNICIAN);
        CarServiceRequest request = request(5);
        request.setAssignedTechnician(employee(10, EmployeeRole.TECHNICIAN));
        RequestReport report = report(request, employee(20, EmployeeRole.PRICING));
        when(reportRepo.findById(1)).thenReturn(Optional.of(report));

        assertThrows(ApiException.class, () -> service.getEmpReportByReportId(1, other));
    }

    @Test
    void assignedEmployeeCanOpenTheSpecificReportId() {
        Employee technician = employee(10, EmployeeRole.TECHNICIAN);
        CarServiceRequest request = request(5);
        request.setAssignedTechnician(technician);
        request.setCustomer(customerWithName());
        request.setCar(carWithModel());
        request.setServiceOption(ServiceOption.ALL);
        RequestReport report = report(request, employee(20, EmployeeRole.PRICING));
        when(reportRepo.findById(1)).thenReturn(Optional.of(report));
        when(partRepo.findByReport_Id(1)).thenReturn(java.util.List.of());
        when(approvalRepo.findByReport_Id(1)).thenReturn(Optional.empty());

        assertEquals(1, service.getEmpReportByReportId(1, technician).getReportId());
    }

    @Test
    void pricingReportAuthorCannotUseReportIdAfterAssignmentIsAbsent() {
        Employee pricingAuthor = employee(20, EmployeeRole.PRICING);
        CarServiceRequest request = request(5);
        request.setAssignedPricingEmployee(employee(21, EmployeeRole.PRICING));
        RequestReport report = report(request, pricingAuthor);
        when(reportRepo.findById(1)).thenReturn(Optional.of(report));

        assertThrows(ApiException.class,
                () -> service.getEmpReportByReportId(1, pricingAuthor));
    }

    private static Employee employee(int id, EmployeeRole role) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setEmployeeRole(role);
        return employee;
    }

    private static CarServiceRequest request(int id) {
        CarServiceRequest request = new CarServiceRequest();
        request.setId(id);
        return request;
    }

    private static RequestReport report(CarServiceRequest request, Employee author) {
        RequestReport report = new RequestReport();
        report.setId(1);
        report.setRequest(request);
        report.setCreatedBy(author);
        report.setVersionType(ReportVersionType.PRICING);
        report.setLatest(true);
        return report;
    }

    private static Customer customerWithName() {
        User user = new User();
        user.setFullName("Test Customer");
        Customer customer = new Customer();
        customer.setUser(user);
        return customer;
    }

    private static Car carWithModel() {
        CarModel model = new CarModel();
        model.setName("Test Model");
        Car car = new Car();
        car.setModel(model);
        return car;
    }
}
