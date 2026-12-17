package org.example.tears;

import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Customer;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.RequestImageRepository;
import org.example.tears.Repository.RequestReportRepository;
import org.example.tears.Service.CarServiceRequestService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Customer request details: "employeeReportReceived" must not depend on the number of sent reports.
 * A request can have several sent reports (pricing v1, customer modification v2, ...). Railway has
 * four such requests (9: three sent reports; 13, 16, 46: two each); the old single-row lookup threw
 * NonUniqueResultException (HTTP 500) for them.
 */
@ExtendWith(MockitoExtension.class)
class RequestDetailsSentReportTest {

    @Mock CarServiceRequestRepository requestRepository;
    @Mock RequestReportRepository reportRepo;
    @Mock RequestImageRepository imageRepo;
    @Mock RequestMapper requestMapper;

    @InjectMocks CarServiceRequestService service;

    private CarServiceRequest request(int id, int customerId) {
        Customer customer = new Customer();
        customer.setId(customerId);
        CarServiceRequest request = new CarServiceRequest();
        request.setId(id);
        request.setCustomer(customer);
        when(requestRepository.findById(id)).thenReturn(Optional.of(request));
        when(imageRepo.findByRequestIdAndVisibleToCustomerTrue(id)).thenReturn(List.of());
        return request;
    }

    @Test
    void totalPrice_finalPriceWins_thenEstimated_thenNull() {
        CarServiceRequest priced = request(1, 1);
        priced.setFinalPrice(589);
        priced.setEstimatedPrice(287.5);
        CarServiceRequest estimated = request(2, 1);
        estimated.setEstimatedPrice(287.5);
        request(3, 1); // neither price yet: must not throw (null unboxing in the ternary)

        assertEquals(589.0, service.getRequestDetails(1, 1).getTotalPrice());
        assertEquals(287.5, service.getRequestDetails(1, 2).getTotalPrice());
        assertNull(service.getRequestDetails(1, 3).getTotalPrice());
    }

    @Test
    void noReportSent_reportNotReceived() {
        request(10, 3);
        when(reportRepo.existsByRequest_IdAndSentTrue(10)).thenReturn(false);

        assertFalse(service.getRequestDetails(3, 10).isEmployeeReportReceived());
        verify(reportRepo).existsByRequest_IdAndSentTrue(10);
    }

    @Test
    void oneReportSent_reportReceived() {
        request(124, 4);
        when(reportRepo.existsByRequest_IdAndSentTrue(124)).thenReturn(true);

        assertTrue(service.getRequestDetails(4, 124).isEmployeeReportReceived());
    }

    @Test
    void severalReportsSent_reportReceivedWithoutError() {
        // request 9 on Railway: reports 9 (v2), 11 (v3), 12 (v4) are all sent
        request(9, 5);
        when(reportRepo.existsByRequest_IdAndSentTrue(9)).thenReturn(true);

        assertTrue(service.getRequestDetails(5, 9).isEmployeeReportReceived());
    }
}
