package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.InspectionCycleTrigger;
import org.example.tears.Enums.PricingCycleStatus;
import org.example.tears.Enums.RepairCycleEndReason;

import java.time.LocalDateTime;
import java.util.List;

/** تاريخ دورات الطلب: الفحص، التسعير (وتقاريرها)، الشراء، الإصلاح. لا شيء يُحذف أو يُستبدل. */
@Data
public class RequestCyclesDto {

    private Integer requestId;
    private List<InspectionCycleItem> inspectionCycles;
    private List<PricingCycleItem> pricingCycles;
    private List<PurchaseTaskItem> purchaseTasks;
    private List<RepairCycleItem> repairCycles;

    @Data
    public static class InspectionCycleItem {
        private Integer id;
        private Integer cycleNumber;
        private InspectionCycleTrigger trigger;
        private LocalDateTime startedAt;
        private LocalDateTime endedAt;
    }

    @Data
    public static class PricingCycleItem {
        private Integer id;
        private Integer cycleNumber;
        private Integer inspectionCycleNumber;
        private PricingCycleStatus status;
        private String pricingEmployeeName;
        private LocalDateTime sentAt;
        private LocalDateTime pricedAt;
        private List<Integer> reportIds;
    }

    @Data
    public static class PurchaseTaskItem {
        private Integer id;
        private Integer reportId;
        private String reportNumber;
        private String pricingEmployeeName;
        private LocalDateTime sentAt;
        private LocalDateTime completedAt;
        private int invoiceCount;
    }

    @Data
    public static class RepairCycleItem {
        private Integer id;
        private Integer cycleNumber;
        private Integer reportId;
        private Integer purchaseTaskId;
        private LocalDateTime startedAt;
        private LocalDateTime endedAt;
        private RepairCycleEndReason endReason;
        private int invoiceCount;
    }
}
