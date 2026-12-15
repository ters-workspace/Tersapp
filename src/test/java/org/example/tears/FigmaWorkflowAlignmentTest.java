package org.example.tears;

import org.example.tears.DTO.TimelineItemDto;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.RequestPart;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Service.LaborCostPolicy;
import org.example.tears.Service.RepairCycleService;
import org.example.tears.Service.RequestWorkflowService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * مطابقة مسار الطلب مع التصميم: ترتيب المراحل (التجربة بعد الإصلاح)، أسماء الخط الزمني،
 * وأجور اليد «للقطعة الواحدة» (تُضرب في العدد للطلبات الجديدة فقط).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FigmaWorkflowAlignmentTest {

    @Mock CarServiceRequestRepository requestRepo;

    @Mock org.example.tears.Service.RealtimeEventService realtimeEvents;


    @InjectMocks RequestWorkflowService workflowService;

    @Test
    void flowOrderPutsTestingAfterRepairAndBeforeDelivery() {
        StaffRequestStatus[] flow = {
                StaffRequestStatus.NEW, StaffRequestStatus.RECEIVED, StaffRequestStatus.INSPECTION_IN_PROGRESS,
                StaffRequestStatus.PARTS_REGISTERING, StaffRequestStatus.PRICING, StaffRequestStatus.REPORT_WRITING,
                StaffRequestStatus.PURCHASING, StaffRequestStatus.REPAIRING, StaffRequestStatus.TESTING,
                StaffRequestStatus.DELIVERY_IN_PROGRESS, StaffRequestStatus.DELIVERED};

        for (int i = 0; i < flow.length; i++) {
            assertEquals(i, flow[i].flowPosition(), flow[i].name());
        }
        assertTrue(StaffRequestStatus.TESTING.passed(StaffRequestStatus.REPAIRING));
        assertTrue(StaffRequestStatus.TESTING.passed(StaffRequestStatus.PARTS_REGISTERING));
        assertFalse(StaffRequestStatus.TESTING.reached(StaffRequestStatus.DELIVERY_IN_PROGRESS));
        assertTrue(StaffRequestStatus.DELIVERY_IN_PROGRESS.reached(StaffRequestStatus.DELIVERY_IN_PROGRESS));
    }

    @Test
    void timelineFollowsTheDesignOrderAndMarksEarlierStagesDuringTesting() {
        CarServiceRequest request = new CarServiceRequest();
        request.setId(12);
        request.setStaffStatus(StaffRequestStatus.TESTING);
        request.setCreatedAt(LocalDateTime.now().minusDays(3));
        request.setRepairAt(LocalDateTime.now().minusDays(1));
        request.setTestingAt(LocalDateTime.now());
        when(requestRepo.findById(12)).thenReturn(Optional.of(request));

        List<TimelineItemDto> timeline = workflowService.getTimeline(12);
        List<StaffRequestStatus> order = timeline.stream().map(TimelineItemDto::getStatus).toList();

        assertEquals(List.of(
                StaffRequestStatus.NEW, StaffRequestStatus.RECEIVED, StaffRequestStatus.INSPECTION_IN_PROGRESS,
                StaffRequestStatus.PARTS_REGISTERING, StaffRequestStatus.PRICING, StaffRequestStatus.REPORT_WRITING,
                StaffRequestStatus.PURCHASING, StaffRequestStatus.REPAIRING, StaffRequestStatus.TESTING,
                StaffRequestStatus.DELIVERY_IN_PROGRESS, StaffRequestStatus.DELIVERED), order);

        TimelineItemDto parts = item(timeline, StaffRequestStatus.PARTS_REGISTERING);
        TimelineItemDto purchasing = item(timeline, StaffRequestStatus.PURCHASING);
        TimelineItemDto testing = item(timeline, StaffRequestStatus.TESTING);
        TimelineItemDto ready = item(timeline, StaffRequestStatus.DELIVERY_IN_PROGRESS);

        assertTrue(parts.getCompleted());
        assertTrue(purchasing.getCompleted());
        assertEquals("قيد التجربة", testing.getTitle());
        assertTrue(testing.getCurrent());
        assertEquals("جاهز للتسليم", ready.getTitle());
        assertFalse(ready.getCompleted());
    }

    @Test
    void laborIsPerUnitForNewRequests() {
        RequestPart part = part(LocalDateTime.of(2026, 12, 10, 9, 0), 100, 4, 50);

        assertTrue(LaborCostPolicy.isPerUnit(part));
        assertEquals(200, LaborCostPolicy.laborTotal(part));
        // القطع 100 × 4 = 400 + الأجور 50 × 4 = 200
        assertEquals(600.0, RepairCycleService.lineAmount(part));
    }

    @Test
    void olderRequestsKeepTheirLaborAsTheWholeLine() {
        RequestPart part = part(LocalDateTime.of(2026, 12, 9, 23, 59), 100, 4, 50);

        assertFalse(LaborCostPolicy.isPerUnit(part));
        assertEquals(50, LaborCostPolicy.laborTotal(part));
        assertEquals(450.0, RepairCycleService.lineAmount(part));
    }

    @Test
    void missingLaborOrQuantityCountsAsZero() {
        assertEquals(0, LaborCostPolicy.laborTotal(part(LocalDateTime.of(2026, 12, 11, 10, 0), 100, 4, null)));
        assertEquals(0, LaborCostPolicy.laborTotal(part(LocalDateTime.of(2026, 12, 11, 10, 0), 100, null, 50)));
        assertEquals(0, LaborCostPolicy.laborTotal(null));
    }

    private static TimelineItemDto item(List<TimelineItemDto> timeline, StaffRequestStatus status) {
        return timeline.stream().filter(t -> t.getStatus() == status).findFirst().orElseThrow();
    }

    private static RequestPart part(LocalDateTime requestCreatedAt, Integer price, Integer quantity, Integer labor) {
        CarServiceRequest request = new CarServiceRequest();
        request.setCreatedAt(requestCreatedAt);
        RequestPart part = new RequestPart();
        part.setRequest(request);
        part.setFinalPrice(price);
        part.setQuantity(quantity);
        part.setLaborCost(labor);
        return part;
    }
}
