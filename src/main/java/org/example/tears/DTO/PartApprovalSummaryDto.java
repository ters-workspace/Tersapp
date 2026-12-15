package org.example.tears.DTO;

import lombok.Data;
import org.example.tears.Enums.ReportDecisionStatus;

@Data
public class PartApprovalSummaryDto {
    private Integer requestId;
    private Integer reportId;
    private Integer reportVersion;
    private Integer pricingCycleNumber;
    private Boolean currentReport;       // الإصدار الحالي الذي يقبل القرارات والدفع
    private ReportDecisionStatus decisionStatus;
    private Integer totalParts;
    private Integer approvedCount;
    private Integer rejectedCount;
    private Integer pendingCount;
    private Integer paidCount;
    private Integer paymentInProgressCount;
    private Integer approvedUnpaidCount;
    // المبلغ المستحق للقطع المعتمدة غير المدفوعة (قبل كوبون الدفع إن وُجد)
    private Double dueSubtotal;
    private Double dueDiscount;
    private Double dueVat;
    private Double amountDue;
    private Double paidTotal;            // مجموع ما سُدّد فعلًا للطلب (كل المحاولات المؤكدة)
    private Boolean readyForRepair;      // كل القطع مقرَّرة، والمعتمدة كلها مدفوعة، وقطعة مدفوعة واحدة على الأقل
}
