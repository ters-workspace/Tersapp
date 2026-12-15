package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.PricingRequestCardDto;
import org.example.tears.DTO.PricingRequestDetailsDto;
import org.example.tears.DTO.PricingTimelineDto;
import org.example.tears.Enums.PricingStatus;
import org.example.tears.Enums.ReportDecisionStatus;
import org.example.tears.Enums.InvoiceType;
import org.example.tears.DTO.PricingDocumentDto;
import org.example.tears.Model.RequestInvoice;
import org.example.tears.Repository.RequestInvoiceRepository;
import org.example.tears.Mapper.PricingRequestMapper;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Employee;
import org.example.tears.Model.RequestReport;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.RequestReportRepository;
import org.example.tears.Repository.PurchaseTaskRepository;
import org.example.tears.Model.PurchaseTask;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
@Service
@RequiredArgsConstructor
public class PricingQueryService {

    private final CarServiceRequestRepository requestRepo;
    private final PricingRequestMapper pricingRequestMapper;
    private final RequestReportRepository reportRepo;
    private final PurchaseTaskRepository purchaseRepo;
    private final PartPaymentService partPaymentService;
    private final RequestInvoiceRepository invoiceRepo;


    public List<PricingRequestCardDto> getMyRequests(Employee employee) {

        return requestRepo.findByAssignedPricingEmployee(employee)
                .stream()
                .map(pricingRequestMapper::toPricingCardDto)
                .toList();
    }


    public PricingRequestDetailsDto getRequestDetails(
            Integer requestId,
            Employee employee
    ) {

        CarServiceRequest request =
                requestRepo.findById(requestId)
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        if (request.getAssignedPricingEmployee() == null ||
                !request.getAssignedPricingEmployee().getId().equals(employee.getId())) {

            throw new ApiException("غير مصرح لك");
        }
        PricingRequestDetailsDto dto =
                pricingRequestMapper.toPricingDetailsDto(request);


        RequestReport report =
                reportRepo.findByRequest_IdAndLatestTrue(request.getId())
                        .orElse(null);

        dto.setTimeline(buildPricingTimeline(request, report));
        dto.setDocuments(buildDocuments(request));

        if(report != null){

            dto.setReportVersion(report.getVersion());

            dto.setReportReady(true);

            dto.setReportNumber(
                    "PR-" +
                            request.getOrderNumber() +
                            "-V" +
                            report.getVersion()
            );

            dto.setReportSent(report.isSent());

            if (report.isSent()) {
                ReportDecisionStatus decision =
                        PartPaymentService.decisionStatus(partPaymentService.partStates(report));
                dto.setCustomerDecision(decision.name());
                dto.setCustomerDecisionLabel(switch (decision) {
                    case AWAITING_DECISION, PARTIALLY_DECIDED -> "الطلب بانتظار موافقة أو رفض العميل";
                    case ALL_APPROVED -> "تم موافقة العميل";
                    case ALL_REJECTED -> "تم رفض العميل للتقرير";
                    case MIXED -> "وافق العميل على بعض القطع";
                });
            }

        }


        return dto;
    }

    /**
     * مستندات «إجراءات الطلب» لموظف التسعير بالترتيب المعروض في التصميم:
     * فاتورة الشراء، تقرير الموافقة (التقرير الذي اعتمده العميل وأُرسلت قطعه للشراء)، تقرير التسعير.
     */
    private List<PricingDocumentDto> buildDocuments(CarServiceRequest request) {
        Integer id = request.getId();
        List<PricingDocumentDto> docs = new ArrayList<>();
        PurchaseTask purchase = purchaseRepo.findTopByRequest_IdOrderBySentAtDescIdDesc(id).orElse(null);

        RequestInvoice invoice = purchase == null ? null
                : invoiceRepo.findByPurchaseTask_IdOrderByUploadedAtAscIdAsc(purchase.getId()).stream()
                        .filter(i -> i.getType() == InvoiceType.PURCHASE)
                        .reduce((first, second) -> second)
                        .orElse(null);
        docs.add(new PricingDocumentDto(
                "PURCHASE_INVOICE",
                "فاتورة شراء",
                invoice == null ? null : "فاتورة شراء قطع سيارة (" + plate(request) + ")" + extension(invoice.getOriginalName()),
                purchase != null && purchase.isCompleted() && invoice != null,
                invoice == null ? null : "/api/v1/tears/invoices/" + invoice.getId() + "/download"
        ));

        boolean approvalReady = purchase != null && purchase.getReport() != null;
        docs.add(new PricingDocumentDto(
                "APPROVAL_REPORT",
                "تقرير الموافقة",
                approvalReady ? "تقرير موافقة سيارة (" + plate(request) + ").pdf" : null,
                approvalReady,
                approvalReady ? "/api/v1/tears/pricing/requests/" + id + "/approval-report/download" : null
        ));

        PricingStatus status = request.getPricingStatus();
        boolean priced = status == PricingStatus.PRICED || status == PricingStatus.PURCHASING
                || status == PricingStatus.DUNE;
        docs.add(new PricingDocumentDto(
                "PRICING_REPORT",
                "تقرير التسعير",
                priced ? "تقرير التسعير.pdf" : null,
                priced,
                priced ? "/api/v1/tears/pricing/requests/" + id + "/download_report" : null
        ));
        return docs;
    }

    // رقم اللوحة بالعربي كما في التصميم: (ت ر س - 123)
    private String plate(CarServiceRequest request) {
        String plate = request.getCar() == null ? null
                : pricingRequestMapper.formatArabicPlate(request.getCar().getPlateNumberArabic());
        return plate == null || plate.isBlank() ? request.getOrderNumber() : plate;
    }

    private static String extension(String originalName) {
        if (originalName == null) return ".pdf";
        int dot = originalName.lastIndexOf('.');
        return dot < 0 ? ".pdf" : originalName.substring(dot).toLowerCase();
    }

    private List<PricingTimelineDto> buildPricingTimeline(
            CarServiceRequest request,
            RequestReport report
    ) {

        List<PricingTimelineDto> list = new ArrayList<>();

        list.add(new PricingTimelineDto(
                "جديدة",
                PricingStatus.NEW,
                request.getLastUpdated(),
                request.getPricingStatus().ordinal() >= PricingStatus.NEW.ordinal(),
                request.getPricingStatus() == PricingStatus.NEW
        ));

        list.add(new PricingTimelineDto(
                "جاري التسعير",
                PricingStatus.PRICING,
                request.getPricingAt(),
                request.getPricingStatus().ordinal() >= PricingStatus.PRICING.ordinal(),
                request.getPricingStatus() == PricingStatus.PRICING
        ));

        list.add(new PricingTimelineDto(
                "تم التسعير",
                PricingStatus.PRICED,
                request.getLastUpdated(),
                request.getPricingStatus().ordinal() >= PricingStatus.PRICED.ordinal(),
                request.getPricingStatus() == PricingStatus.PRICED
        ));

        list.add(new PricingTimelineDto(
                "إنشاء تقرير التسعير",
                PricingStatus.PRICED,
                report == null ? null : report.getCreatedAt(),
                report != null,
                false
        ));

        list.add(new PricingTimelineDto(
                "إرسال التقرير لموظف الصيانة",
                PricingStatus.PRICED,
                report != null && report.isSent()
                        ? request.getLastUpdated()
                        : null,
                report != null && report.isSent(),
                false
        ));

        // الشراء: يظهر تلقائيًا عند إرسال موظف الصيانة القطع المعتمدة والمدفوعة، ولا يكتمل إلا بفاتورة شراء
        PurchaseTask purchase = purchaseRepo
                .findTopByRequest_IdOrderBySentAtDescIdDesc(request.getId()).orElse(null);
        list.add(new PricingTimelineDto(
                "جاري الشراء",
                PricingStatus.PURCHASING,
                purchase == null ? null : purchase.getSentAt(),
                purchase != null && purchase.isCompleted(),
                request.getPricingStatus() == PricingStatus.PURCHASING
        ));

        // «تم الانتهاء»: حالة مهمة موظف التسعير عند وصول الطلب لجاري التسليم (ليست تسليم الطلب)
        list.add(new PricingTimelineDto(
                "تم الانتهاء",
                PricingStatus.DUNE,
                null,
                request.getPricingStatus() == PricingStatus.DUNE,
                request.getPricingStatus() == PricingStatus.DUNE
        ));

        return list;
    }


}
