package org.example.tears.Mapper;

import lombok.AllArgsConstructor;
import org.example.tears.DTO.*;
import org.example.tears.Enums.*;
import org.example.tears.InpDTO.LocationDto;
import org.example.tears.Model.*;
import org.example.tears.OutDTO.EmployeeRequestDetailsDto;
import org.example.tears.Repository.RequestApprovalRepository;
import org.example.tears.Repository.RequestNoteRepository;
import org.example.tears.Repository.RequestReportRepository;
import org.example.tears.Repository.RequestStatusHistoryRepository;
import org.example.tears.Repository.RequestImageRepository;
import org.example.tears.Repository.PaymentIntentRepository;
import org.example.tears.Repository.WarrantyRepository;
import org.example.tears.Service.VehicleReceivingImageService;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
@AllArgsConstructor
public class RequestMapper {

    private final RequestReportRepository reportRepo;
    private final RequestApprovalRepository approvalRepo;
    private final WarrantyRepository warrantyRepo;
    private final RequestNoteRepository noteRepo;
    private final RequestStatusHistoryRepository statusHistoryRepo;
    private final RequestImageRepository imageRepo;
    private final PaymentIntentRepository paymentIntentRepo;


    public RequestSummaryDto toSummaryDto(CarServiceRequest req) {

        RequestSummaryDto dto = new RequestSummaryDto();

        dto.setId(req.getId());
        dto.setOrderNumber(req.getOrderNumber());

        dto.setServiceName(
                req.getServiceOption() != null
                        ? req.getServiceOption().name()
                        : null
        );

        dto.setStatus(
                req.getStaffStatus() != null
                        ? req.getStaffStatus().name()
                        : null
        );

        dto.setStage(
                req.getStage() != null
                        ? req.getStage().name()
                        : null
        );

        dto.setCreatedAt(req.getCreatedAt());

        if (req.getCustomer() != null &&
                req.getCustomer().getUser() != null) {

            dto.setCustomerName(
                    req.getCustomer().getUser().getFullName()
            );

            dto.setCustomerPhone(
                    req.getCustomer().getUser().getPhoneNumber()
            );
        }

        if (req.getLocation() != null) {
            dto.setCity(
                    extractCity(req.getLocation().getAddress())
            );
        }

        if (req.getAssignedTechnician() != null &&
                req.getAssignedTechnician().getUser() != null) {

            dto.setAssignedTechnician(
                    req.getAssignedTechnician().getUser().getFullName()
            );
        }

        return dto;
    }

    private String extractCity(String address) {

        if (address == null || address.isBlank()) {
            return address;
        }

        String[] parts = address.split("،");

        return parts[parts.length - 1].trim();
    }

    public EmployeeRequestResponseDto toEmployeeCardDto(
            CarServiceRequest r
    ) {

        EmployeeRequestResponseDto dto =
                new EmployeeRequestResponseDto();

        // ===========================
        // Request
        // ===========================

        dto.setId(r.getId());
        dto.setOrderNumber(r.getOrderNumber());

        if (r.getStaffStatus() != null) {
            dto.setStatus(
                    r.getStaffStatus().name()
            );
        }

        dto.setRequestState(
                mapRequestState(r)
        );

        dto.setCreatedAt(
                r.getCreatedAt()
        );

        // ===========================
        // Warranty
        // ===========================

        dto.setWarrantyEligible(
                isWarrantyEligible(r)
        );

        Optional<WarrantyRequest> warranty =
                warrantyRepo.findByRequestId(r.getId());

        dto.setWarrantyRequest(
                warranty.isPresent()
        );

        dto.setWarrantyRequestId(
                warranty.map(WarrantyRequest::getId)
                        .orElse(null)
        );

        dto.setWarrantyRequestId(
                warranty.map(WarrantyRequest::getId)
                        .orElse(null)
        );

        dto.setRequestType(
                warranty.isPresent()
                        ? "WARRANTY"
                        : "NORMAL"
        );

        dto.setWarrantyDescription(
                warranty.map(WarrantyRequest::getDescription)
                        .orElse(null)
        );

        dto.setWarrantyStatus(
                warranty.map(WarrantyRequest::getStatus)
                        .map(Enum::name)
                        .orElse(null)
        );

        // ===========================
        // Problem
        // ===========================

        dto.setProblemDescription(
                r.getProblemDescription()
        );

        dto.setNotes(
                getRequestNotes(r)
        );

        // ===========================
        // Car
        // ===========================

        if (r.getCar() != null &&
                r.getCar().getModel() != null) {

            dto.setCarModelName(
                    r.getCar()
                            .getModel()
                            .getName()
            );

            dto.setCarModelNameAr(
                    r.getCar()
                            .getModel()
                            .getNameAr()
            );

            dto.setPlateNumberArabic(
                    formatArabicPlate(
                            r.getCar()
                                    .getPlateNumberArabic()
                    )
            );

            dto.setPlateNumberEnglish(
                    formatEnglishPlate(
                            r.getCar()
                                    .getPlateNumberEnglish()
                    )
            );
        }

        // ===========================
        // Address
        // ===========================

        if (r.getLocation() != null) {

            dto.setAddress(
                    r.getLocation()
                            .getAddress()
            );
        }

        // ===========================
        // Service
        // ===========================

        if (r.getServiceOption() != null) {

            dto.setServiceOption(
                    r.getServiceOption()
                            .name()
            );
        }

        return dto;
    }


    public String mapRequestState(
            CarServiceRequest req
    ) {

        if (req.getCustomerStatus()
                == CustomerRequestStatus.CANCELED) {

            return RequestState.CANCELLED.name();
        }

        if (req.getCustomerStatus()
                == CustomerRequestStatus.DELIVERED) {

            return RequestState.COMPLETED.name();
        }

        return RequestState.ACTIVE.name();
    }

    public EmployeeRequestDetailsDto toEmployeeDetailsDto(
            CarServiceRequest r
    ) {

        EmployeeRequestDetailsDto dto =
                new EmployeeRequestDetailsDto();

        applyRequestActions(dto, r);

        // ===========================
        // Basic Data
        // ===========================

        dto.setId(r.getId());
        dto.setOrderNumber(r.getOrderNumber());
        dto.setAppointmentDate(r.getAppointmentDate());
        dto.setAppointmentTime(r.getAppointmentTime());
        dto.setInitialPaid(r.isInitialPaid());
        dto.setFinalPaid(r.isFinalPaid());
        dto.setPaymentStatus(r.getPaymentStatus());
        dto.setPaymentMethod(r.getPaymentMethod());
        dto.setOriginalPrice(r.getOriginalPrice());
        dto.setDiscount(r.getDiscount());
        dto.setVatAmount(r.getVatAmount());
        dto.setInitialPaymentAmount(r.getInitialPaymentAmount());
        dto.setFinalPrice(r.getFinalPrice());
        dto.setRemainingAmount(r.getRemainingAmount());
        dto.setCouponValid(r.getCouponValid());

        dto.setCustomerSelectedDelivery(
                r.getCustomerSelectedDelivery()
        );

        dto.setDeliveryDate(
                r.getDeliveryDate()
        );

        dto.setDeliveryTime(
                r.getDeliveryTime()
        );

        if (r.getDeliveryDate() != null) {

            dto.setDeliveryDay(
                    r.getDeliveryDate()
                            .getDayOfWeek()
                            .getDisplayName(
                                    TextStyle.FULL,
                                    new Locale("ar")
                            )
            );
        }

        if (r.getDeliveryLocation() != null) {

            dto.setDeliveryLocation(
                    r.getDeliveryLocation().getAddress()
            );
        }

        // ===========================
        // Status
        // ===========================

        if (r.getStaffStatus() != null) {

            dto.setStatus(
                    r.getStaffStatus().name()
            );
        }

        if (r.getServiceOption() != null) {

            dto.setServiceOption(
                    r.getServiceOption().name()
            );
        }

        // ===========================
        // Timeline
        // ===========================

        RequestReport report =
                reportRepo.findByRequest_IdAndLatestTrue(r.getId())
                        .orElse(null);

        dto.setTimeline(
                buildTimeline(r, report)
        );

        List<RequestReport> reports = reportRepo
                .findByRequest_IdOrderByCreatedAtAsc(r.getId());
        dto.setReports(reports.stream().map(this::toEmployeeReportCard).toList());
        dto.setActivityTimeline(buildEmployeeActivityTimeline(r, reports));

        // ===========================
        // Problem
        // ===========================

        // ملاحظة العميل الأصلية
        dto.setProblemDescription(
                r.getProblemDescription()
        );

        // كل الملاحظات الإضافية
        dto.setNotes(
                getRequestNotes(r)
        );

        List<RequestImage> requestImages = imageRepo.findByRequest_Id(r.getId());
        dto.setImages(requestImages.stream().map(image -> {
            RequestImageDto imageDto = new RequestImageDto();
            imageDto.setId(image.getId());
            imageDto.setImageUrl(image.getImageUrl());
            imageDto.setUploadedAt(image.getUploadedAt());
            imageDto.setStatus(image.getUploadedAtStatus() == null
                    ? null : image.getUploadedAtStatus().name());
            imageDto.setReceivingSession(
                    image.getUploadedAtStatus() == VehicleReceivingImageService.RECEIVING_IMAGE_TAG);
            return imageDto;
        }).toList());
        // نفس قاعدة العد المستخدمة في الخدمة: صور الاستلام المحفوظة فعليًا
        long receivingImagesCount = imageRepo.countByRequest_IdAndUploadedAtStatus(
                r.getId(), VehicleReceivingImageService.RECEIVING_IMAGE_TAG);
        boolean receivingComplete =
                receivingImagesCount >= VehicleReceivingImageService.MIN_RECEIVING_IMAGES;
        dto.setReceivingImagesCount((int) receivingImagesCount);
        dto.setMinimumReceivingImages(VehicleReceivingImageService.MIN_RECEIVING_IMAGES);
        dto.setCanUploadReceivingImages(r.getStaffStatus() == StaffRequestStatus.NEW
                || r.getStaffStatus() == StaffRequestStatus.RECEIVED);
        // الاستلام يُكمل من حالة NEW فقط (عادة يتم تلقائيًا عند الصورة الخامسة)
        dto.setCanCompleteReceiving(r.getStaffStatus() == StaffRequestStatus.NEW
                && receivingComplete);
        dto.setCanStartInspection(r.getStaffStatus() == StaffRequestStatus.RECEIVED
                && receivingComplete);

        // ===========================
        // Approval
        // ===========================

        RequestApproval approval = report == null
                ? null
                : approvalRepo.findByReport_Id(report.getId()).orElse(null);

        dto.setCustomerApproved(
                approval == null
                        ? null
                        : approval.getApproved()
        );

        // ===========================
        // Customer
        // ===========================

        if (r.getCustomer() != null) {

            dto.setCustomerName(
                    r.getCustomer()
                            .getUser()
                            .getFullName()
            );

            dto.setCustomerPhone(
                    r.getCustomer()
                            .getUser()
                            .getPhoneNumber()
            );
        }

        // ===========================
        // Car
        // ===========================

        if (r.getCar() != null) {

            dto.setCarModelName(
                    r.getCar()
                            .getModel()
                            .getName()
            );

            dto.setCarModelNameAr(
                    r.getCar()
                            .getModel()
                            .getNameAr()
            );

            dto.setPlateNumberArabic(
                    formatArabicPlate(
                            r.getCar().getPlateNumberArabic()
                    )
            );

            dto.setPlateNumberEnglish(
                    formatEnglishPlate(
                            r.getCar().getPlateNumberEnglish()
                    )
            );

            if (r.getLocation() != null) {

                dto.setAddress(
                        r.getLocation().getAddress()
                );
                dto.setLocationTitle(r.getLocation().getTitle());
                dto.setCity(r.getLocation().getCity());
                dto.setLocationLatitude(r.getLocation().getLat());
                dto.setLocationLongitude(r.getLocation().getLng());
                if (r.getLocation().getLat() != null && r.getLocation().getLng() != null) {
                    dto.setGoogleMapsUrl("https://www.google.com/maps/search/?api=1&query="
                            + r.getLocation().getLat() + "," + r.getLocation().getLng());
                }
            }

            // ===========================
            // Pricing Employee
            // ===========================

            if (r.getAssignedPricingEmployee() != null) {

                dto.setPricingEmployeeName(
                        r.getAssignedPricingEmployee()
                                .getUser()
                                .getFullName()
                );

                dto.setPricingEmployeePhone(
                        r.getAssignedPricingEmployee()
                                .getUser()
                                .getPhoneNumber()
                );
            }
        }

        dto.setCreatedAt(
                r.getCreatedAt()
        );

        return dto;
    }

    private EmployeeReportCardDto toEmployeeReportCard(RequestReport report) {
        EmployeeReportCardDto dto = new EmployeeReportCardDto();
        dto.setReportId(report.getId());
        dto.setReportName(reportDisplayName(report));
        dto.setReportNumber(report.getReportNumber());
        dto.setVersion(report.getVersion());
        dto.setVersionType(report.getVersionType());
        dto.setCreatedAt(report.getCreatedAt());
        dto.setLatest(report.getLatest());
        dto.setSent(report.isSent());
        approvalRepo.findByReport_Id(report.getId()).ifPresentOrElse(approval ->
                dto.setStatus(approval.getApproved() == null ? "PENDING"
                        : approval.getApproved() ? "APPROVED" : "REJECTED"),
                () -> dto.setStatus("UNKNOWN"));
        dto.setPreviewUrl("/api/v1/tears/employee/requests/reports/"
                + report.getId() + "/preview");
        dto.setFileUrl("/api/v1/tears/employee/requests/reports/"
                + report.getId() + "/download");
        return dto;
    }


    private List<EmployeeRequestActivityDto> buildEmployeeActivityTimeline(
            CarServiceRequest request,
            List<RequestReport> reports
    ) {
        List<EmployeeRequestActivityDto> items = new ArrayList<>();
        List<RequestStatusHistory> history = statusHistoryRepo
                .findByRequest_IdOrderByChangedAtAsc(request.getId());
        for (int i = 0; i < history.size(); i++) {
            RequestStatusHistory record = history.get(i);
            boolean current = i == history.size() - 1
                    && record.getStaffStatus() == request.getStaffStatus();
            EmployeeRequestActivityDto item = new EmployeeRequestActivityDto();
            item.setEventType("ACTION");
            item.setTitle(employeeActionName(record.getStaffStatus()));
            item.setStatus(current ? "IN_PROGRESS"
                    : record.getStaffStatus() == null ? "UNKNOWN" : "COMPLETED");
            item.setDate(record.getChangedAt());
            item.setCompleted(!current);
            item.setCurrent(current);
            items.add(item);
        }
        for (RequestReport report : reports) {
            EmployeeReportCardDto card = toEmployeeReportCard(report);
            EmployeeRequestActivityDto item = new EmployeeRequestActivityDto();
            item.setEventType("REPORT");
            item.setTitle(card.getReportName());
            item.setStatus(card.getStatus());
            item.setDate(report.getCreatedAt());
            item.setCompleted(!"PENDING".equals(card.getStatus()));
            item.setCurrent(Boolean.TRUE.equals(report.getLatest())
                    && "PENDING".equals(card.getStatus()));
            item.setReportId(report.getId());
            item.setReportName(card.getReportName());
            item.setReportNumber(report.getReportNumber());
            item.setVersion(report.getVersion());
            item.setVersionType(report.getVersionType());
            item.setFileUrl(card.getFileUrl());
            items.add(item);
        }
        paymentIntentRepo.findAllForRequest(request.getId()).forEach(intent -> {
            EmployeeRequestActivityDto item = new EmployeeRequestActivityDto();
            item.setEventType("PAYMENT");
            item.setTitle(intent.getType() == PaymentIntentType.FINAL_PAYMENT
                    ? "دفعة التقرير" : "الدفعة الأولية");
            item.setStatus(intent.getPaymentStatus() == null
                    ? "UNKNOWN" : intent.getPaymentStatus().name());
            item.setDate(intent.getPaidAt() != null ? intent.getPaidAt() : intent.getCreatedAt());
            item.setCompleted(intent.getPaymentStatus() == PaymentStatus.PAID);
            item.setCurrent(intent.getPaymentStatus() == PaymentStatus.INITIATED
                    || intent.getPaymentStatus() == PaymentStatus.PENDING);
            if (intent.getReport() != null) {
                RequestReport report = intent.getReport();
                item.setReportId(report.getId());
                item.setReportName(reportDisplayName(report));
                item.setReportNumber(report.getReportNumber());
                item.setVersion(report.getVersion());
                item.setVersionType(report.getVersionType());
                item.setFileUrl("/api/v1/tears/employee/requests/reports/"
                        + report.getId() + "/download");
            }
            items.add(item);
        });
        for (RequestNoteDTO note : getRequestNotes(request)) {
            EmployeeRequestActivityDto item = new EmployeeRequestActivityDto();
            item.setEventType("NOTE");
            item.setTitle("ملاحظة على الطلب");
            item.setDescription(note.getNote());
            item.setStatus("COMPLETED");
            item.setDate(note.getCreatedAt());
            item.setCompleted(true);
            item.setCurrent(false);
            items.add(item);
        }
        items.sort(java.util.Comparator.comparing(EmployeeRequestActivityDto::getDate,
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
        return items;
    }

    private String reportDisplayName(RequestReport report) {
        String name = report.getVersionType() == ReportVersionType.PRICING
                ? "تقرير التسعير"
                : report.getVersionType() == ReportVersionType.CUSTOMER_MODIFICATION
                ? "التقرير المعدل" : "تقرير الصيانة";
        return report.getVersion() == null ? name : name + " - الإصدار " + report.getVersion();
    }

    private String employeeActionName(StaffRequestStatus status) {
        if (status == null) return "إجراء الطلب";
        return switch (status) {
            case NEW -> "إنشاء الطلب";
            case RECEIVED -> "استلام السيارة";
            case INSPECTION_IN_PROGRESS -> "الفحص";
            case TESTING -> "قيد التجربة";
            case PARTS_REGISTERING -> "تسجيل القطع المطلوبة";
            case PRICING -> "التسعير";
            case REPORT_WRITING -> "إرفاق التقرير";
            case PURCHASING -> "جاري شراء القطع";
            case REPAIRING -> "الإصلاح";
            case DELIVERY_IN_PROGRESS -> "جاهز للتسليم";
            case DELIVERED -> "تم التسليم";
        };
    }

    // حقول شاشة "إجراءات الطلب" عند الفني
    private void applyRequestActions(
            EmployeeRequestDetailsDto dto,
            CarServiceRequest r
    ) {

        if (r.getLocation() != null) {
            dto.setCity(r.getLocation().getCity());
        }

        // قطع العمل فقط (نسخ التقارير لها report_id)
        int partsCount = r.getParts() == null ? 0
                : (int) r.getParts().stream().filter(p -> p.getReport() == null).count();
        int imagesCount = r.getImages() == null ? 0 : r.getImages().size();

        dto.setPartsCount(partsCount);
        dto.setPartsRegistered(partsCount > 0);
        dto.setImagesCount(imagesCount);

        dto.setPricingEmployeeSelected(
                r.getSelectedPricingEmployee() != null
        );

        dto.setCanSendToPricing(
                r.getStaffStatus() == StaffRequestStatus.PARTS_REGISTERING
                        && partsCount > 0
                        && r.getSelectedPricingEmployee() != null
        );
    }

    private List<TimelineItemDto> buildTimeline(
            CarServiceRequest r,
            RequestReport report
    ){

        List<TimelineItemDto> list = new ArrayList<>();

        list.add(new TimelineItemDto(
                "تم إنشاء الطلب",
                StaffRequestStatus.NEW,
                r.getCreatedAt(),
                r.getCreatedAt() != null,
                r.getStaffStatus() == StaffRequestStatus.NEW
        ));

        list.add(new TimelineItemDto(
                "تم استلام السيارة",
                StaffRequestStatus.RECEIVED,
                r.getReceivedAt(),
                r.getReceivedAt() != null,
                r.getStaffStatus() == StaffRequestStatus.RECEIVED
        ));

        list.add(new TimelineItemDto(
                "جاري الفحص",
                StaffRequestStatus.INSPECTION_IN_PROGRESS,
                r.getInspectionAt(),
                r.getInspectionAt() != null,
                r.getStaffStatus() == StaffRequestStatus.INSPECTION_IN_PROGRESS
        ));

        list.add(new TimelineItemDto(
                "تسجيل القطع",
                StaffRequestStatus.PARTS_REGISTERING,
                r.getPartsRegisteredAt(),
                r.getPartsRegisteredAt() != null,
                r.getStaffStatus() == StaffRequestStatus.PARTS_REGISTERING
        ));

        list.add(new TimelineItemDto(
                "جاري التسعير",
                StaffRequestStatus.PRICING,
                r.getPricingAt(),
                r.getPricingAt() != null,
                r.getPricingStatus() == PricingStatus.PRICING
        ));

        list.add(new TimelineItemDto(
                "تم التسعير",
                StaffRequestStatus.PRICING,
                report == null ? null : report.getCreatedAt(),
                r.getPricingStatus() == PricingStatus.PRICED,
                false
        ));

        list.add(new TimelineItemDto(
                "إنشاء التقرير",
                StaffRequestStatus.PRICING,
                report == null ? null : report.getCreatedAt(),
                report != null,
                false
        ));

        list.add(new TimelineItemDto(
                "إرفاق التقرير",
                StaffRequestStatus.REPORT_WRITING,
                r.getReportWrittenAt(),
                r.getStaffStatus().reached(StaffRequestStatus.REPORT_WRITING),
                r.getStaffStatus() == StaffRequestStatus.REPORT_WRITING
        ));
        list.add(new TimelineItemDto(
                "جاري شراء القطع",
                StaffRequestStatus.PURCHASING,
                null,
                r.getStaffStatus().passed(StaffRequestStatus.PURCHASING),
                r.getStaffStatus() == StaffRequestStatus.PURCHASING
        ));
        list.add(new TimelineItemDto(
                "جاري الإصلاح",
                StaffRequestStatus.REPAIRING,
                r.getRepairAt(),
                r.getRepairAt() != null,
                r.getStaffStatus() == StaffRequestStatus.REPAIRING
        ));

        list.add(new TimelineItemDto(
                "قيد التجربة",
                StaffRequestStatus.TESTING,
                r.getTestingAt(),
                r.getTestingAt() != null,
                r.getStaffStatus() == StaffRequestStatus.TESTING
        ));

        list.add(new TimelineItemDto(
                "جاهز للتسليم",
                StaffRequestStatus.DELIVERY_IN_PROGRESS,
                r.getLastUpdated(),
                r.getStaffStatus().reached(StaffRequestStatus.DELIVERY_IN_PROGRESS),
                r.getStaffStatus() == StaffRequestStatus.DELIVERY_IN_PROGRESS
        ));

        list.add(new TimelineItemDto(
                "تم التسليم",
                StaffRequestStatus.DELIVERED,
                r.getDeliveredAt(),
                r.getDeliveredAt() != null,
                r.getStaffStatus() == StaffRequestStatus.DELIVERED
        ));

        return list;
    }


    public EmployeeListDto toEmployeeAdminDto(
            Employee employee,
            Long completedRequests,
            Long assignedRequests
    ) {

        EmployeeListDto dto =
                new EmployeeListDto();

        dto.setEmpId(employee.getId());


        dto.setFullName(
                employee.getUser().getFullName()
        );

        dto.setEmployeeCode(
                employee.getEmployeeCode()
        );

        dto.setEmail(
                employee.getUser().getEmail()
        );

        dto.setPhone(
                employee.getUser().getPhoneNumber()
        );

        if (employee.getCity() != null) {
            dto.setCity(
                    employee.getCity().name()
            );
        }

        dto.setJobTitle(
                employee.getJobTitle()
        );

        dto.setStatus(
                employee.getUser().getStatus().name()
        );

        dto.setJoinedAt(
                employee.getUser().getCreatedAt()
        );

        dto.setCompletedRequests(
                completedRequests
        );
        dto.setAssignedRequests(assignedRequests);

        return dto;
    }

    public String formatEnglishPlate(String plate) {

        if (plate == null || plate.length() < 4) {
            return plate;
        }

        String letters = plate.substring(0, 3);
        String numbers = plate.substring(3);

        return letters + "-" + numbers;
    }

    public String formatArabicPlate(String plate) {

        if (plate == null || plate.isBlank()) {
            return plate;
        }

        String[] parts = plate.trim().split("\\s+");

        if (parts.length == 4) {
            return parts[0] + " " + parts[1] + " " + parts[2] + " - " + parts[3];
        }

        return plate;
    }

    public boolean isWarrantyEligible(CarServiceRequest request) {

        return request.getDeliveredAt() != null
                && LocalDateTime.now().isBefore(
                request.getDeliveredAt().plusDays(30)
        );
    }

    private RequestNoteDTO toRequestNoteDto(RequestNote note) {

        RequestNoteDTO dto = new RequestNoteDTO();

        dto.setId(note.getId());
        dto.setNote(note.getNote());

        if (note.getType() != null) {
            dto.setType(note.getType().name());
        }

        dto.setCreatedAt(note.getCreatedAt());

        // الحالة وقت إنشاء الملاحظة
        dto.setRequestStatus(
                note.getRequestStatus()
        );

        if (note.getEmployee() != null) {

            dto.setEmployeeId(
                    note.getEmployee().getId()
            );

            if (note.getEmployee().getUser() != null) {

                dto.setEmployeeName(
                        note.getEmployee()
                                .getUser()
                                .getFullName()
                );
            }
        }

        return dto;
    }


    public List<RequestNoteDTO> getRequestNotes(
            CarServiceRequest request
    ) {

        return noteRepo
                .findByRequestOrderByCreatedAtAsc(request)
                .stream()
                .map(this::toRequestNoteDto)
                .toList();
    }

    public EmployeeWarrantyDetailsDto toEmployeeWarrantyDetailsDto(
            WarrantyRequest warranty,
            List<EmployeeWarrantyStatusHistoryDto> timeline
    ) {

        EmployeeWarrantyDetailsDto dto =
                new EmployeeWarrantyDetailsDto();

        CarServiceRequest request =
                warranty.getRequest();

        // =========================
        // Warranty
        // =========================

        dto.setWarrantyId(
                warranty.getId()
        );

        dto.setRequestId(
                request != null
                        ? request.getId()
                        : null
        );

        dto.setOrderNumber(
                request != null
                        ? request.getOrderNumber()
                        : null
        );

        dto.setStatus(
                warranty.getStatus()
        );

        dto.setDescription(
                warranty.getDescription()
        );

        // =========================
        // Customer
        // =========================

        if (warranty.getCustomer() != null &&
                warranty.getCustomer().getUser() != null) {

            dto.setCustomerName(
                    warranty.getCustomer()
                            .getUser()
                            .getFullName()
            );

            dto.setCustomerPhone(
                    warranty.getCustomer()
                            .getUser()
                            .getPhoneNumber()
            );
        }

        // =========================
        // Car
        // =========================

        if (request != null &&
                request.getCar() != null &&
                request.getCar().getModel() != null) {

            dto.setCarModelName(
                    request.getCar()
                            .getModel()
                            .getName()
            );

            dto.setCarModelNameAr(
                    request.getCar()
                            .getModel()
                            .getNameAr()
            );

            if (request.getServiceOption() != null) {
                dto.setServiceOption(
                        request.getServiceOption().name()
                );
            }

            dto.setPlateNumberArabic(
                    formatArabicPlate(
                            request.getCar()
                                    .getPlateNumberArabic()
                    )
            );

            dto.setPlateNumberEnglish(
                    formatEnglishPlate(
                            request.getCar()
                                    .getPlateNumberEnglish()
                    )
            );
        }

        if (request.getLocation() != null) {

            dto.setAddress(
                    request.getLocation().getAddress()
            );
        }


        // ===========================
        // Warranty Receiving Appointment
        // ===========================

        dto.setReceivingDate(
                warranty.getReceivingDate()
        );

        dto.setReceivingTime(
                warranty.getReceivingTime()
        );

        if (warranty.getReceivingLocation() != null) {
            dto.setReceivingLocation(
                    mapLocation(warranty.getReceivingLocation())
            );
        }

        // ===========================
        // Warranty Delivery Appointment
        // ===========================

        dto.setDeliveryDate(
                warranty.getDeliveryDate()
        );

        dto.setDeliveryTime(
                warranty.getDeliveryTime()
        );

        if (warranty.getDeliveryLocation() != null) {
            dto.setDeliveryLocation(
                    mapLocation(warranty.getDeliveryLocation())
            );
        }

        dto.setCreatedAt(
                warranty.getCreatedAt()
        );
        // =========================
        // Images
        // =========================

        dto.setImages(
                warranty.getImages()
                        .stream()
                        .map(img -> {

                            WarrantyImageResponseDto imageDto =
                                    new WarrantyImageResponseDto();

                            imageDto.setId(img.getId());
                            imageDto.setImageUrl(img.getImageUrl());

                            if (img.getType() != null) {
                                imageDto.setType(
                                        img.getType().name()
                                );
                            }

                            return imageDto;
                        })
                        .toList()
        );

        // =========================
        // Timeline
        // =========================

        dto.setTimeline(timeline);

        return dto;
    }

    private LocationDto mapLocation(Location loc) {
        if (loc == null) return null;

        LocationDto dto = new LocationDto();
        dto.setId(loc.getId());
        dto.setLat(loc.getLat());
        dto.setLng(loc.getLng());
        dto.setAddress(loc.getAddress());
        return dto;
    }

    public EmployeeSupportListDto toEmployeeSupportDto(Employee employee) {

        EmployeeSupportListDto dto = new EmployeeSupportListDto();

        dto.setId(employee.getId());

        dto.setFullName(
                employee.getUser().getFullName()
        );

        dto.setEmployeeCode(
                employee.getEmployeeCode()
        );

        dto.setEmail(
                employee.getUser().getEmail()
        );

        dto.setPhone(
                employee.getUser().getPhoneNumber()
        );

        dto.setCity(
                employee.getCity() != null
                        ? employee.getCity().name()
                        : null
        );

        dto.setJobTitle(
                employee.getJobTitle()
        );

        return dto;
    }


    public EmployeeCompletedRequestDto toEmployeeCompletedRequestDto(
            CarServiceRequest r
    ) {
        EmployeeCompletedRequestDto dto =
                new EmployeeCompletedRequestDto();

        dto.setId(r.getId());
        dto.setOrderNumber(r.getOrderNumber());

        dto.setServiceName(
                r.getServiceOption() != null
                        ? r.getServiceOption().name()
                        : null
        );

        if (r.getCustomer() != null &&
                r.getCustomer().getUser() != null) {

            dto.setCustomerName(
                    r.getCustomer().getUser().getFullName()
            );
        }

        if (r.getLocation() != null) {
            dto.setCity(r.getLocation().getCity());
        }

        dto.setCompletedAt(r.getDeliveredAt());
        dto.setStatus("COMPLETED");

        return dto;
    }
    public EmployeeAssignedRequestDto toEmployeeAssignedRequestDto(
            CarServiceRequest r
    ) {
        EmployeeAssignedRequestDto dto =
                new EmployeeAssignedRequestDto();

        dto.setId(r.getId());
        dto.setOrderNumber(r.getOrderNumber());

        dto.setServiceName(
                r.getServiceOption() != null
                        ? r.getServiceOption().name()
                        : null
        );

        if (r.getCustomer() != null &&
                r.getCustomer().getUser() != null) {

            dto.setCustomerName(
                    r.getCustomer().getUser().getFullName()
            );

            dto.setCustomerPhone(
                    r.getCustomer().getUser().getPhoneNumber()
            );
        }

        return dto;
    }


}
