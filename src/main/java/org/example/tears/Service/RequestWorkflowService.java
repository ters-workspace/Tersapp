package org.example.tears.Service;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Enums.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.example.tears.Enums.CustomerRequestStatus.UNDER_REPAIR;

@Service
@RequiredArgsConstructor
public class RequestWorkflowService {

    private final CarServiceRequestRepository requestRepo;
    private final EmployeeRepository employeeRepo;
    private final RequestNoteRepository noteRepo;
    private final RequestReportRepository reportRepo;
    private final RequestApprovalRepository approvalRepo;
    private final RequestStatusHistoryRepository historyRepo;
    private final WarrantyStatusHistoryRepository warrantyHistoryRepos;
    private final NotificationService notificationService;
    private final RequestImageRepository imageRepo;
    private final SocketService socketService;
    private final VehicleReceivingImageService receivingImageService;
    private final WarrantyRepository warrantyRepo;
    private final WarrantyService warrantyService;
    private final RequestApprovalService requestApprovalService;
    private final CarServiceRequestService carServiceRequestService;
    private final RequestQueryService requestQueryService;
    private final RequestMapper requestMapper;
    private final EntityManager entityManager;
    private final RepairReportService repairReportService;
    private final PartPaymentService partPaymentService;
    private final RepairFlowService repairFlowService;
    private final RealtimeEventService realtimeEvents;

    @Transactional
    public void updateStatus(
            Integer requestId,
            StaffRequestStatus status,
            Integer employeeId,
            String note) {

        CarServiceRequest req = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() ->
                        new ApiException("الطلب غير موجود"));

        if (req.getAssignedTechnician() == null ||
                !employeeId.equals(req.getAssignedTechnician().getId())) {

            throw new ApiException("غير مصرح لك");
        }

        // التسعير والشراء لهما إجراءات خاصة (الإرسال للتسعير / الإرسال للشراء)
        if (status == StaffRequestStatus.PRICING || status == StaffRequestStatus.PURCHASING) {
            throw new ApiException("هذه الحالة لها إجراء خاص");
        }

        // NEW -> RECEIVED عبر نفس مسار الاستلام (شرط 5 صور محفوظة)
        if (req.getStaffStatus() == StaffRequestStatus.NEW
                && status == StaffRequestStatus.RECEIVED) {
            markVehicleReceived(req, employeeId, note);
            return;
        }

        // RECEIVED -> INSPECTION_IN_PROGRESS: بدء الفحص يتطلب استلامًا مكتملًا
        if (req.getStaffStatus() == StaffRequestStatus.RECEIVED
                && status == StaffRequestStatus.INSPECTION_IN_PROGRESS) {
            receivingImageService.assertReceivingComplete(req.getId(),
                    "لا يمكن بدء الفحص قبل اكتمال صور استلام السيارة.");
        }

        validateStatusTransition(
                req.getStaffStatus(),
                status
        );

        if (req.getStaffStatus() == StaffRequestStatus.REPORT_WRITING
                && status == StaffRequestStatus.REPAIRING) {
            RequestReport report = reportRepo.findByRequest_IdAndLatestTrue(requestId)
                    .orElseThrow(() -> new ApiException("لا يوجد تقرير حالي"));
            RequestApproval approval = approvalRepo.findByReport_Id(report.getId())
                    .orElseThrow(() -> new ApiException("لا يوجد قرار موافقة للتقرير"));
            // جاهزية لكل قطعة: كل القطع مقرَّرة، المعتمدة كلها مدفوعة، وقطعة مدفوعة واحدة على الأقل.
            // المرفوضة وغير المدفوعة لا تُعتبر جاهزة للإصلاح. الدفع الكامل القديم يبقى مقبولًا.
            boolean legacyPaid = req.isFinalPaid() && Boolean.TRUE.equals(approval.getApproved())
                    && partPaymentService.legacyFullPayment(report) != null;
            if (!legacyPaid && !PartPaymentService.readyForRepair(partPaymentService.partStates(report))) {
                throw new ApiException("لا يمكن بدء الإصلاح قبل أن يقرر العميل كل القطع ويسدد القطع المعتمدة");
            }
            // القطع المعتمدة والمدفوعة في هذا التقرير تمر بمرحلة الشراء أولًا
            repairFlowService.assertNoPendingPurchase(report);
        }

        // «جاري شراء القطع» → «جاري الإصلاح»: بعد إنهاء الشراء بفاتورة شراء
        if (req.getStaffStatus() == StaffRequestStatus.PURCHASING
                && status == StaffRequestStatus.REPAIRING) {
            repairFlowService.assertPurchaseCompleted(requestId);
        }

        // «جاري الإصلاح» → «قيد الاختبار»: فاتورة الإصلاح لدورة الإصلاح الحالية شرط
        if (req.getStaffStatus() == StaffRequestStatus.REPAIRING
                && status == StaffRequestStatus.TESTING) {
            repairFlowService.finishRepairCycleForTesting(requestId);
        }

        if (status == StaffRequestStatus.DELIVERED &&
                !Boolean.TRUE.equals(req.getCustomerSelectedDelivery())) {

            throw new ApiException(
                    "لا يمكن إنهاء الطلب قبل أن يحدد العميل موعد وطريقة التسليم"
            );
        }

        Employee employee =
                employeeRepo.findById(employeeId)
                        .orElseThrow(() ->
                                new ApiException("الموظف غير موجود"));

        StaffRequestStatus previousStatus = req.getStaffStatus();
        req.setStaffStatus(status);

        // الدورات: كل دخول إلى الإصلاح دورة إصلاح، وبدء الفحص (أو الرجوع إليه من الاختبار) دورة فحص
        if (status == StaffRequestStatus.REPAIRING) {
            repairFlowService.startRepairCycle(req, employee);
        }
        if (status == StaffRequestStatus.INSPECTION_IN_PROGRESS) {
            repairFlowService.startInspectionCycle(req, employee,
                    previousStatus == StaffRequestStatus.TESTING
                            ? InspectionCycleTrigger.TEST_FAILED
                            : InspectionCycleTrigger.INITIAL);
        }
        // مهمة موظف التسعير: «تم الانتهاء» عند الوصول لجاري التسليم بعد اكتمال التسعير
        // (حالة مهمة الموظف فقط؛ لا تعني تسليم الطلب)
        if (status == StaffRequestStatus.DELIVERY_IN_PROGRESS
                && req.getPricingStatus() == PricingStatus.PRICED) {
            req.setPricingStatus(PricingStatus.DUNE);
        }

        switch (status) {

            case RECEIVED -> {
                // NEW -> RECEIVED is handled only after persisted-photo validation above.
            }

            case DELIVERY_IN_PROGRESS ->
                    req.setCustomerStatus(
                            CustomerRequestStatus.READY_FOR_DELIVERY
                    );

            case DELIVERED -> {
                req.setCustomerStatus(
                        CustomerRequestStatus.DELIVERED
                );

                req.setStage(
                        WorkflowStage.DELIVERED
                );
            }

            default ->
                    req.setCustomerStatus(
                            mapCustomerStatus(status)
                    );
        }

        if (status == StaffRequestStatus.DELIVERY_IN_PROGRESS) {

            notificationService.send(
                    req.getCustomer().getUser(),

                    NotificationType.REQUEST_STATUS_CHANGED,
                    NotificationCategory.REQUEST,

                    "السيارة جاهزة للتسليم",

                    "تم تجهيز سيارتك للتسليم، وسيتم تسليمها في الموعد الذي اخترته.",
                    "Your car is ready for delivery",
                    "Your car has been prepared for delivery and will be delivered at the time you selected.",

                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.REQUEST,
                    req.getId().toString(),
                    NotificationSection.REQUESTS,
                    "READY_FOR_DELIVERY:" + req.getId()
            );
        }

        if (status == StaffRequestStatus.DELIVERED) {

            socketService.send(
                    "/topic/past-orders/" + req.getCustomer().getUser().getId(),
                    carServiceRequestService.toHistoryDto(req)
            );

            socketService.send(
                    "/topic/employee-request-details/" +
                            req.getId(),

                    requestMapper.toEmployeeDetailsDto(req)
            );
            notificationService.notifyRequestCustomer(req, NotificationTemplate.SERVICE_COMPLETED, null,
                    "SERVICE_COMPLETED:" + req.getId());
        }

        req.setLastUpdated(LocalDateTime.now());

        updateStaffTimestamps(req, status);

        saveEmployeeNote(req, employee, note);

        saveHistory(req, employeeId, previousStatus);

        requestRepo.save(req);

        socketService.send(
                "/topic/current-orders/" +
                        req.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(req)
        );

        socketService.send(
                "/topic/request/" + req.getId(),
                carServiceRequestService.toDetailsDto(req)
        );

        Employee assignedTechnician =
                req.getAssignedTechnician();

        if (assignedTechnician != null &&
                assignedTechnician.getUser() != null) {

            socketService.send(
                    "/topic/employee-requests/" +
                            assignedTechnician.getUser().getId(),

                    requestQueryService.getMyRequests(
                            assignedTechnician,
                            null,
                            "ALL"
                    )
            );
        }

        socketService.send(
                "/topic/employee-request-details/" +
                        req.getId(),

                requestMapper.toEmployeeDetailsDto(req)
        );

        // إشعار العميل عند تغيّر الحالة الفعلي فقط (قاعدة Figma)، بدون إشعار عام مكرر
        // للحالات التي لها إشعار خاص أعلاه (جاهزة للتسليم / تم التسليم).
        if (status == StaffRequestStatus.REPAIRING) {
            notificationService.notifyRequestCustomer(req, NotificationTemplate.SERVICE_STARTED, null,
                    "SERVICE_STARTED:" + req.getId());
        } else if (status != previousStatus
                && status != StaffRequestStatus.DELIVERY_IN_PROGRESS
                && status != StaffRequestStatus.DELIVERED) {
            notificationService.send(
                    req.getCustomer().getUser(),

                    NotificationType.REQUEST_STATUS_CHANGED,
                    NotificationCategory.REQUEST,

                    "تم تحديث حالة الطلب",

                    "تم تحديث حالة طلبك رقم #"
                            + req.getOrderNumber(),
                    "Request status updated",
                    "The status of your request #" + req.getOrderNumber() + " has been updated.",

                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.REQUEST,
                    req.getId().toString(),
                    NotificationSection.REQUESTS,
                    null // قد تتكرر نفس الحالة بعد الرجوع؛ نافذة التكرار القصيرة تكفي
            );
        }

        if (status != previousStatus) {
            realtimeEvents.requestStatusChanged(req);
        }
    }


    private void validateStatusTransition(
            StaffRequestStatus current,
            StaffRequestStatus next) {

        switch (current) {

            case NEW -> {
                if (next != StaffRequestStatus.RECEIVED) {
                    throw new ApiException("يجب إكمال استلام السيارة (5 صور) قبل الانتقال لأي مرحلة أخرى");
                }
            }

            case RECEIVED -> {
                if (next != StaffRequestStatus.INSPECTION_IN_PROGRESS) {
                    throw new ApiException("بعد استلام السيارة، يجب بدء الفحص");
                }
            }

            case INSPECTION_IN_PROGRESS -> {
                if (next != StaffRequestStatus.PARTS_REGISTERING) {
                    throw new ApiException("انتقال غير صحيح");
                }
            }

            case PARTS_REGISTERING -> {
                if (next != StaffRequestStatus.PRICING) {
                    throw new ApiException("انتقال غير صحيح");
                }
            }

            case REPORT_WRITING -> {
                // REPAIRING مباشرة فقط إن لم يكن في التقرير قطع تحتاج شراء (يُتحقق منه في updateStatus)
                if (next != StaffRequestStatus.REPAIRING) {
                    throw new ApiException("انتقال غير صحيح");
                }
            }
            case PURCHASING -> {
                if (next != StaffRequestStatus.REPAIRING) {
                    throw new ApiException("بعد شراء القطع يجب بدء الإصلاح");
                }
            }

            case REPAIRING -> {
                if (next != StaffRequestStatus.TESTING &&
                        next != StaffRequestStatus.PARTS_REGISTERING) {

                    throw new ApiException("انتقال غير صحيح");
                }
            }

            case TESTING -> {
                if (next != StaffRequestStatus.DELIVERY_IN_PROGRESS &&
                        next != StaffRequestStatus.INSPECTION_IN_PROGRESS) {
                    throw new ApiException("انتقال غير صحيح");
                }
            }

            case DELIVERY_IN_PROGRESS -> {
                if (next != StaffRequestStatus.DELIVERED) {
                    throw new ApiException("انتقال غير صحيح");
                }
            }

            default ->
                    throw new ApiException(
                            "لا يمكن تحديث هذه الحالة"
                    );
        }
    }


    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VehicleReceivingUploadResultDto receiveCar(
            Integer requestId,
            Integer employeeId,
            String note,
            List<MultipartFile> images
    ) {
        return storeReceivingImages(requestId, employeeId, images, note);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VehicleReceivingUploadResultDto uploadReceivingImages(
            Integer requestId,
            Integer employeeId,
            List<MultipartFile> images
    ) {
        return storeReceivingImages(requestId, employeeId, images, null);
    }

    private VehicleReceivingUploadResultDto storeReceivingImages(
            Integer requestId,
            Integer employeeId,
            List<MultipartFile> images,
            String note
    ) {
        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        validateReceivingEmployeeAndStatus(request, employeeId);
        if (images != null && !images.isEmpty()
                && receivingImageService.countSavedReceivingImages(requestId)
                        >= VehicleReceivingImageService.MAX_RECEIVING_IMAGES) {
            throw new ApiException(VehicleReceivingImageService.MAX_IMAGES_MESSAGE);
        }

        // كل صورة تُحفظ في معاملة مستقلة (REQUIRES_NEW) قبل قفل الطلب،
        // حتى لا يتعارض إدراج صف الصورة (المرتبط بمفتاح أجنبي) مع قفل صف الطلب.
        List<String> failures = new ArrayList<>();
        int saved = storeReceivingImageBatch(request, images, failures);

        // نقفل الطلب ثم نعيد قراءته من قاعدة البيانات: دفعة أخرى متزامنة قد تكون
        // نقلته إلى RECEIVED، ولا نريد تسجيل الانتقال أو الإشعار مرتين.
        entityManager.refresh(request, LockModeType.PESSIMISTIC_WRITE);

        long total = receivingImageService.countSavedReceivingImages(requestId);
        if (request.getStaffStatus() == StaffRequestStatus.NEW
                && total >= VehicleReceivingImageService.MIN_RECEIVING_IMAGES) {
            markVehicleReceived(request, employeeId, note);
        } else {
            if (saved > 0) {
                requestRepo.save(request);
            }
            socketService.send(
                    "/topic/employee-request-details/" + requestId,
                    requestMapper.toEmployeeDetailsDto(request)
            );
        }

        return new VehicleReceivingUploadResultDto(
                saved,
                failures.size(),
                total,
                VehicleReceivingImageService.MIN_RECEIVING_IMAGES,
                total >= VehicleReceivingImageService.MIN_RECEIVING_IMAGES,
                request.getStaffStatus() == null ? null : request.getStaffStatus().name(),
                failures);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void completeVehicleReceiving(Integer requestId, Integer employeeId, String note) {
        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        validateReceivingEmployeeAndStatus(request, employeeId);
        if (request.getStaffStatus() == StaffRequestStatus.NEW) {
            markVehicleReceived(request, employeeId, note);
        }
        // إذا كان الطلب RECEIVED مسبقًا (انتقل تلقائيًا عند الصورة الخامسة) فالعملية متكررة وآمنة.
    }

    private int storeReceivingImageBatch(CarServiceRequest request,
                                         List<MultipartFile> images,
                                         List<String> failures) {
        if (images == null || images.isEmpty()) return 0;
        int saved = 0;
        for (MultipartFile image : images) {
            String name = image == null || image.getOriginalFilename() == null
                    ? "image" : image.getOriginalFilename();
            try {
                RequestImage stored = receivingImageService.storeReceivingImage(request.getId(), image);
                if (stored == null || stored.getImageUrl() == null) {
                    // لم يُنشأ صف محفوظ فعليًا؛ لا تُحتسب
                    failures.add(name + ": لم يتم حفظ الصورة");
                    continue;
                }
                if (request.getReceivedImageUrl() == null) {
                    request.setReceivedImageUrl(stored.getImageUrl());
                }
                saved++;
            } catch (RuntimeException uploadFailure) {
                // الصورة الفاشلة ليس لها صف في request_image ولا تُحتسب أبدًا.
                failures.add(name + ": " + (uploadFailure.getMessage() == null
                        ? "فشل رفع الصورة" : uploadFailure.getMessage()));
            }
        }
        return saved;
    }

    /**
     * حذف صورة استلام: قبل تأكيد الاستلام (NEW) يُسمح بحذف أي صورة،
     * وبعده (RECEIVED) يُسمح بحذف الصور الإضافية فقط بحيث لا يقل المحفوظ عن 5 صور.
     * يُحذف صف الصورة فقط، ويبقى الملف المرفوع في التخزين.
     */
    @Transactional
    public long deleteReceivingImage(Integer requestId, Integer imageId, Integer employeeId) {
        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        validateReceivingEmployeeAndStatus(request, employeeId);

        RequestImage image = imageRepo.findById(imageId)
                .filter(img -> img.getRequest() != null && requestId.equals(img.getRequest().getId()))
                .filter(img -> img.getUploadedAtStatus() == VehicleReceivingImageService.RECEIVING_IMAGE_TAG)
                .orElseThrow(() -> new ApiException("الصورة غير موجودة في صور استلام هذا الطلب"));

        long saved = receivingImageService.countSavedReceivingImages(requestId);
        if (request.getStaffStatus() != StaffRequestStatus.NEW
                && saved <= VehicleReceivingImageService.MIN_RECEIVING_IMAGES) {
            throw new ApiException("لا يمكن حذف الصورة بعد تأكيد الاستلام؛ يجب أن تبقى "
                    + VehicleReceivingImageService.MIN_RECEIVING_IMAGES + " صور أساسية على الأقل");
        }

        if (request.getImages() != null) {
            request.getImages().removeIf(img -> imageId.equals(img.getId()));
        }
        imageRepo.delete(image);

        if (image.getImageUrl() != null && image.getImageUrl().equals(request.getReceivedImageUrl())) {
            String next = imageRepo.findByRequest_Id(requestId).stream()
                    .filter(img -> !imageId.equals(img.getId()))
                    .filter(img -> img.getUploadedAtStatus() == VehicleReceivingImageService.RECEIVING_IMAGE_TAG)
                    .map(RequestImage::getImageUrl)
                    .findFirst().orElse(null);
            request.setReceivedImageUrl(next);
        }
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);
        imageRepo.flush();

        socketService.send(
                "/topic/employee-request-details/" + requestId,
                requestMapper.toEmployeeDetailsDto(request)
        );
        return receivingImageService.countSavedReceivingImages(requestId);
    }

    private void validateReceivingEmployeeAndStatus(CarServiceRequest request, Integer employeeId) {
        if (employeeId == null
                || request.getAssignedTechnician() == null
                || !employeeId.equals(request.getAssignedTechnician().getId())) {
            throw new ApiException("غير مصرح لك");
        }
        // الرفع مسموح في NEW (بدء الاستلام) وفي RECEIVED (صور إضافية لطلبات قديمة/استكمال).
        if (request.getStaffStatus() != StaffRequestStatus.NEW
                && request.getStaffStatus() != StaffRequestStatus.RECEIVED) {
            throw new ApiException("يمكن رفع صور استلام السيارة للطلبات الجديدة أو قيد الاستلام فقط");
        }
    }

    /**
     * المسار الوحيد للانتقال NEW -> RECEIVED. تستدعيه:
     * رفع الصور (تلقائيًا عند الصورة الخامسة)، receive/complete، و PUT /status.
     */
    private void markVehicleReceived(CarServiceRequest request, Integer employeeId, String note) {
        if (request.getStaffStatus() != StaffRequestStatus.NEW) {
            return;
        }
        receivingImageService.assertReceivingComplete(request.getId(),
                "يجب حفظ 5 صور على الأقل قبل تأكيد استلام السيارة.");

        StaffRequestStatus previousStatus = request.getStaffStatus();
        request.setStaffStatus(StaffRequestStatus.RECEIVED);
        request.setCustomerStatus(CustomerRequestStatus.CAR_RECEIVED);
        request.setStage(WorkflowStage.RECEIVED);
        request.setCurrentEmployee(request.getAssignedTechnician());
        updateStaffTimestamps(request, StaffRequestStatus.RECEIVED);

        Employee employee = employeeRepo.findById(employeeId)
                .orElseThrow(() -> new ApiException("الموظف غير موجود"));
        saveEmployeeNote(request, employee, note);
        saveHistory(request, employeeId, previousStatus);
        requestRepo.save(request);

        socketService.send("/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request));
        socketService.send("/topic/current-orders/" + request.getCustomer().getUser().getId(),
                carServiceRequestService.toCurrentDto(request));
        socketService.send("/topic/request/" + request.getId(),
                carServiceRequestService.toDetailsDto(request));
        notificationService.notifyRequestCustomer(request, NotificationTemplate.REQUEST_IN_PREPARATION, null,
                "IN_PREPARATION:" + request.getId());
    }

    private void saveHistory(CarServiceRequest request, Integer employeeId,
                             StaffRequestStatus previousStatus) {
        RequestStatusHistory history = new RequestStatusHistory();
        history.setRequest(request);
        history.setPreviousStaffStatus(previousStatus);
        history.setStaffStatus(request.getStaffStatus());
        history.setCustomerStatus(request.getCustomerStatus());
        history.setPricingStatus(request.getPricingStatus());
        history.setChangedBy(employeeId);
        history.setChangedAt(LocalDateTime.now());
        historyRepo.save(history);
    }


    public List<TimelineItemDto> getTimeline(Integer requestId){

        CarServiceRequest req = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        List<TimelineItemDto> timeline = new ArrayList<>();

        timeline.add(new TimelineItemDto(
                "إنشاء الطلب",
                StaffRequestStatus.NEW,
                req.getCreatedAt(),
                req.getCreatedAt() != null,
                req.getStaffStatus() == StaffRequestStatus.NEW
        ));

        timeline.add(new TimelineItemDto(
                "تم استلام السيارة",
                StaffRequestStatus.RECEIVED,
                req.getReceivedAt(),
                req.getReceivedAt() != null,
                req.getStaffStatus() == StaffRequestStatus.RECEIVED
        ));

        timeline.add(new TimelineItemDto(
                "جاري الفحص",
                StaffRequestStatus.INSPECTION_IN_PROGRESS,
                req.getInspectionAt(),
                req.getInspectionAt() != null,
                req.getStaffStatus() == StaffRequestStatus.INSPECTION_IN_PROGRESS
        ));

        timeline.add(new TimelineItemDto(
                "تسجيل القطع",
                StaffRequestStatus.PARTS_REGISTERING,
                req.getLastUpdated(),
                req.getStaffStatus().reached(StaffRequestStatus.PARTS_REGISTERING),
                req.getStaffStatus() == StaffRequestStatus.PARTS_REGISTERING
        ));

        timeline.add(new TimelineItemDto(
                "جاري التسعير",
                StaffRequestStatus.PRICING,
                req.getPricingAt(),
                req.getPricingAt() != null,
                req.getStaffStatus() == StaffRequestStatus.PRICING
        ));

        timeline.add(new TimelineItemDto(
                "إرفاق التقرير",
                StaffRequestStatus.REPORT_WRITING,
                req.getReportWrittenAt(),
                req.getReportWrittenAt() != null,
                req.getStaffStatus() == StaffRequestStatus.REPORT_WRITING
        ));

        timeline.add(new TimelineItemDto(
                "جاري شراء القطع",
                StaffRequestStatus.PURCHASING,
                null,
                req.getStaffStatus().passed(StaffRequestStatus.PURCHASING),
                req.getStaffStatus() == StaffRequestStatus.PURCHASING
        ));

        timeline.add(new TimelineItemDto(
                "جاري الإصلاح",
                StaffRequestStatus.REPAIRING,
                req.getRepairAt(),
                req.getRepairAt() != null,
                req.getStaffStatus() == StaffRequestStatus.REPAIRING
        ));

        timeline.add(new TimelineItemDto(
                "قيد التجربة",
                StaffRequestStatus.TESTING,
                req.getTestingAt(),
                req.getTestingAt() != null,
                req.getStaffStatus() == StaffRequestStatus.TESTING
        ));

        timeline.add(new TimelineItemDto(
                "جاهز للتسليم",
                StaffRequestStatus.DELIVERY_IN_PROGRESS,
                null,
                req.getStaffStatus().reached(StaffRequestStatus.DELIVERY_IN_PROGRESS),
                req.getStaffStatus() == StaffRequestStatus.DELIVERY_IN_PROGRESS
        ));

        timeline.add(new TimelineItemDto(
                "تم التسليم",
                StaffRequestStatus.DELIVERED,
                req.getDeliveredAt(),
                req.getDeliveredAt() != null,
                req.getStaffStatus() == StaffRequestStatus.DELIVERED
        ));

        return timeline;
    }


    // =========================
        // حفظ الأوقات
        // =========================
    private void updateStaffTimestamps(
            CarServiceRequest req,
            StaffRequestStatus status
    ) {

        LocalDateTime now = LocalDateTime.now();

        req.setLastUpdated(now);

        switch (status) {

            case RECEIVED ->
                    req.setReceivedAt(now);

            case INSPECTION_IN_PROGRESS ->
                req.setInspectionAt(now);

            case TESTING ->
                    req.setTestingAt(now);

            case PRICING ->
                    req.setPricingAt(now);

            case REPAIRING ->
                    req.setRepairAt(now);

            case PARTS_REGISTERING ->
                    req.setPartsRegisteredAt(now);

            case REPORT_WRITING ->
                    req.setReportWrittenAt(now);

            case DELIVERED ->
                    req.setDeliveredAt(now);
        }
    }



        // =========================
        // حفظ ملاحظة
        // =========================
        private void saveEmployeeNote(
                CarServiceRequest request,
                Employee employee,
                String note
        ) {

            if (note == null || note.isBlank()) {
                return;
            }

            RequestNote requestNote = new RequestNote();

            requestNote.setRequest(request);
            requestNote.setEmployee(employee);
            requestNote.setNote(note);
            requestNote.setType(RequestNoteType.EMPLOYEE);

            // مهم جداً: نحفظ حالة الطلب وقت كتابة الملاحظة
            requestNote.setRequestStatus(
                    request.getStaffStatus()
            );

            requestNote.setCreatedAt(LocalDateTime.now());

            noteRepo.save(requestNote);
        }

        // =========================
        // حفظ History
        // =========================
        private void saveHistory(
                CarServiceRequest req,
                Integer empId
        ) {

            RequestStatusHistory h = new RequestStatusHistory();

            h.setRequest(req);
            h.setStaffStatus(req.getStaffStatus());
            h.setCustomerStatus(req.getCustomerStatus());
            h.setPricingStatus(req.getPricingStatus());

            h.setChangedBy(empId);
            h.setChangedAt(LocalDateTime.now());

            historyRepo.save(h);
        }
    private CustomerRequestStatus mapCustomerStatus(StaffRequestStatus status) {

        return switch (status) {

            case NEW -> CustomerRequestStatus.REQUEST_CREATED;

            case RECEIVED -> CustomerRequestStatus.CAR_RECEIVED;

            case INSPECTION_IN_PROGRESS,
                 TESTING, PARTS_REGISTERING, PRICING -> CustomerRequestStatus.CAR_INSPECTION;

            case REPORT_WRITING -> CustomerRequestStatus.WAITING_APPROVAL;

            case PURCHASING, REPAIRING -> UNDER_REPAIR;

            case DELIVERY_IN_PROGRESS -> CustomerRequestStatus.READY_FOR_DELIVERY;

            case DELIVERED -> CustomerRequestStatus.DELIVERED;
        };
    }


    public Employee getLeastBusyPricingEmployee() {

        List<Employee> pricingEmployees =
                employeeRepo.findByEmployeeRole(EmployeeRole.PRICING);

        if (pricingEmployees.isEmpty()) {
            throw new ApiException("لا يوجد موظف تسعير");
        }

        Employee selected = null;
        long min = Long.MAX_VALUE;

        for (Employee employee : pricingEmployees) {

            long count = requestRepo
                    .countByAssignedPricingEmployee_IdAndPricingStatusIn(
                            employee.getId(),
                            List.of(
                                    PricingStatus.NEW,
                                    PricingStatus.PRICING
                            )
                    );

            if (count < min) {
                min = count;
                selected = employee;
            }
        }

        return selected;
    }

//    public ReportDto preview(
//            Integer requestId,
//            Employee employee
//    ) {
//
//        RequestReport report =
//                getAccessibleReport(requestId, employee);
//
//        CarServiceRequest request = report.getRequest();
//
//        ReportDto dto = new ReportDto();
//
//        dto.setCustomerName(
//                request.getCustomer().getUser().getFullName()
//        );
//
//        dto.setOrderNumber(
//                request.getOrderNumber()
//        );
//
//        dto.setCarModel(
//                request.getCar().getModel().getName()
//        );
//
//        dto.setProblemDescription(
//                request.getProblemDescription()
//        );
//
//        dto.setReportNumber(
//                report.getReportNumber()
//        );
//
//        dto.setVersion(
//                report.getVersion()
//        );
//
//        return dto;
//    }

    @Transactional
    public void sendToCustomer(
            Integer requestId,
            Employee assignedTechnicialEmployee
    ) {
        // منطق الإرسال موحّد في RepairReportService (موظف الصيانة يرسل آخر إصدار للعميل)
        repairReportService.sendLatestReport(requestId, assignedTechnicialEmployee);
    }

    @Transactional
    public void updateWarrantyStatus(
            Integer warrantyId,
            WarrantyStatus newStatus,
            Integer employeeId
    ) {

        WarrantyRequest warranty =
                warrantyRepo.findById(warrantyId)
                        .orElseThrow(() ->
                                new ApiException("طلب الضمان غير موجود"));

        Employee employee =
                employeeRepo.findById(employeeId)
                        .orElseThrow(() ->
                                new ApiException("الموظف غير موجود"));

        if (warranty.getAssignedTechnician() == null ||
                !warranty.getAssignedTechnician()
                        .getId()
                        .equals(employeeId)) {

            throw new ApiException("طلب الضمان غير مسند إليك");
        }


        WarrantyStatus current = warranty.getStatus();

        if (current == newStatus) {
            throw new ApiException(
                    "طلب الضمان بالفعل في هذه الحالة"
            );
        }
        // ============================
        // APPROVED → RECEIVED
        // ============================

        if (current == WarrantyStatus.APPROVED &&
                newStatus == WarrantyStatus.RECEIVED) {

            if (warranty.getReceivingDate() == null ||
                    warranty.getReceivingTime() == null ||
                    warranty.getReceivingLocation() == null) {

                throw new ApiException(
                        "لم يحدد العميل موعد استلام السيارة"
                );
            }

            LocalDateTime now = LocalDateTime.now();

            warranty.setStatus(
                    WarrantyStatus.RECEIVED
            );

            warranty.setUpdatedAt(now);

            warrantyRepo.save(warranty);

            saveWarrantyHistory(
                    warranty,
                    WarrantyStatus.RECEIVED,
                    WarrantyCustomerStatus.VEHICLE_RECEIVED,
                    employee
            );



            notificationService.send(
                    warranty.getCustomer().getUser(),

                    NotificationType.WARRANTY_RECEIVING_CONFIRMED,
                    NotificationCategory.WARRANTY,

                    "تم تأكيد موعد استلام السيارة",
                    "تم تأكيد موعد استلام السيارة لطلب الضمان.",
                    "Car pickup appointment confirmed",
                    "The car pickup appointment for the warranty request has been confirmed.",

                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.WARRANTY,
                    warranty.getId().toString(),
                    NotificationSection.WARRANTY,
                    "WARRANTY_PICKUP_CONFIRMED:" + warranty.getId()
            );

            return;
        }

        if (current == WarrantyStatus.RECEIVED) {
            throw new ApiException(
                    "هذه الحالة لها إجراء خاص، استخدم زر استلام السيارة"
            );
        }

        validateWarrantyTransition(current, newStatus);

        if (newStatus == WarrantyStatus.DELIVERED) {

            if (warranty.getDeliveryLocation() == null ||
                    warranty.getDeliveryDate() == null ||
                    warranty.getDeliveryTime() == null) {

                throw new ApiException(
                        "لا يمكن تسليم السيارة، العميل لم يحدد موقع وموعد التسليم"
                );
            }
        }

        LocalDateTime now = LocalDateTime.now();

        warranty.setStatus(newStatus);
        warranty.setUpdatedAt(now);

        switch (newStatus) {

            case REPAIRING ->
                    warranty.setRepairStartedAt(now);

            case DELIVERED ->
                    warranty.setDeliveredAt(now);

            default -> {
            }
        }

        warrantyRepo.save(warranty);

        saveWarrantyHistory(
                warranty,
                newStatus,
                WarrantyCustomerStatus.VEHICLE_RECEIVED,
                employee
        );

        if (current == WarrantyStatus.APPROVED &&
                newStatus == WarrantyStatus.RECEIVED) {

            if (warranty.getReceivingDate() == null ||
                    warranty.getReceivingTime() == null ||
                    warranty.getReceivingLocation() == null) {

                throw new ApiException(
                        "لم يحدد العميل موعد استلام السيارة"
                );
            }

            warranty.setStatus(WarrantyStatus.RECEIVED);
            warranty.setUpdatedAt(LocalDateTime.now());

            warrantyRepo.save(warranty);

            saveWarrantyHistory(
                    warranty,
                    WarrantyStatus.RECEIVED,
                    WarrantyCustomerStatus.VEHICLE_RECEIVED,
                    employee
            );

            socketService.send(
                    "/topic/warranty/" +
                            warranty.getCustomer()
                                    .getUser()
                                    .getId(),
                    warrantyService.toWarrantyResponseDto(warranty)
            );

            socketService.send(
                    "/topic/warranty-details/" +
                            warranty.getId(),
                    warrantyService.toWarrantyDetailsDto(warranty)
            );

            return;
        }

// ============================
// WebSocket
// ============================

        // ==========================================
        // CUSTOMER
        // ==========================================

        socketService.send(
                "/topic/warranty/" +
                        warranty.getCustomer()
                                .getUser()
                                .getId(),

                warrantyService.toWarrantyResponseDto(warranty)
        );

        socketService.send(
                "/topic/warranty-details/" +
                        warranty.getId(),

                warrantyService.toWarrantyDetailsDto(warranty)
        );

        socketService.send(
                "/topic/current-orders/" +
                        warranty.getCustomer()
                                .getUser()
                                .getId(),

                carServiceRequestService.toCurrentDto(
                        warranty.getRequest()
                )
        );

        socketService.send(
                "/topic/past-orders/" +
                        warranty.getCustomer()
                                .getUser()
                                .getId(),

                carServiceRequestService.toHistoryDto(
                        warranty.getRequest()
                )
        );


// ==========================================
// EMPLOYEE - LIST
// ==========================================

        Employee assignedTechnician =
                warranty.getAssignedTechnician();

        if (assignedTechnician != null &&
                assignedTechnician.getUser() != null) {

            socketService.send(
                    "/topic/employee-requests/" +
                            assignedTechnician.getUser().getId(),

                    requestQueryService.getMyRequests(
                            assignedTechnician,
                            null,
                            "ALL"
                    )
            );



            // ======================================
            // EMPLOYEE - WARRANTY DETAILS
            // ======================================

            socketService.send(
                    "/topic/employee-warranty-details/" +
                            warranty.getId(),

                    requestMapper.toEmployeeWarrantyDetailsDto(
                            warranty,
                            requestQueryService.getWarrantyTimeline(
                                    warranty.getId()
                            )
                    )
            );
        }

        // ============================
        // Notification
        // ============================

        notificationService.send(
                warranty.getCustomer().getUser(),

                NotificationType.WARRANTY_STATUS_UPDATED,
                NotificationCategory.WARRANTY,

                "تم تحديث حالة طلب الضمان",
                "تم تحديث حالة طلب الضمان رقم #"
                        + warranty.getId(),
                "Warranty request status updated",
                "The status of warranty request #" + warranty.getId() + " has been updated.",

                NotificationActionType.OPEN_ENTITY,
                NotificationEntityType.WARRANTY,
                warranty.getId().toString(),
                NotificationSection.WARRANTY,
                null
        );

    }




    private void validateWarrantyTransition(
            WarrantyStatus current,
            WarrantyStatus next
    ) {

        switch (current) {

            case INSPECTION -> {

                if (next != WarrantyStatus.REPAIRING) {
                    throw new ApiException("بعد الفحص يجب بدء الإصلاح");
                }
            }

            case REPAIRING -> {

                if (next != WarrantyStatus.TESTING) {
                    throw new ApiException("بعد الإصلاح يجب الانتقال للتجربة");
                }
            }

            case TESTING -> {

                if (next != WarrantyStatus.DELIVERY_IN_PROGRESS) {
                    throw new ApiException(
                            "بعد التجربة يجب تجهيز السيارة للتسليم"
                    );
                }
            }

            case DELIVERY_IN_PROGRESS -> {

                if (next != WarrantyStatus.DELIVERED) {
                    throw new ApiException("يجب تسليم السيارة");
                }
            }

            default ->
                    throw new ApiException(
                            "لا يمكن تحديث حالة الضمان الحالية"
                    );
        }
    }



    private void saveWarrantyHistory(
            WarrantyRequest warranty,
            WarrantyStatus employeeStatus,
            WarrantyCustomerStatus customerStatus,
            Employee employee
    ) {

        WarrantyStatusHistory history =
                new WarrantyStatusHistory();

        history.setWarrantyRequest(warranty);

        history.setEmployeeStatus(employeeStatus);

        history.setCustomerStatus(customerStatus);

        history.setChangedBy(employee);

        history.setChangedAt(LocalDateTime.now());

        warrantyHistoryRepos.save(history);
    }

    public List<EmployeeWarrantyStatusHistoryDto> getEmployeeWarrantyTimeline(
            Integer warrantyId
    ) {

        return warrantyHistoryRepos
                .findByWarrantyRequest_IdOrderByChangedAtAsc(warrantyId)
                .stream()
                .filter(history ->
                        history.getEmployeeStatus() != null
                )
                .map(history -> {

                    EmployeeWarrantyStatusHistoryDto dto =
                            new EmployeeWarrantyStatusHistoryDto();

                    dto.setStatus(
                            history.getEmployeeStatus()
                    );

                    dto.setChangedAt(
                            history.getChangedAt()
                    );

                    if (history.getChangedBy() != null &&
                            history.getChangedBy().getUser() != null) {

                        dto.setEmployeeName(
                                history.getChangedBy()
                                        .getUser()
                                        .getFullName()
                        );
                    }

                    return dto;
                })
                .toList();
    }

    @Transactional
    public void receiveWarrantyCar(
            Integer warrantyId,
            Integer employeeId,
            List<MultipartFile> images
    ) {

        WarrantyRequest warranty =
                warrantyRepo.findById(warrantyId)
                        .orElseThrow(() ->
                                new ApiException("طلب الضمان غير موجود"));

        Employee employee =
                employeeRepo.findById(employeeId)
                        .orElseThrow(() ->
                                new ApiException("الموظف غير موجود"));

        if (warranty.getAssignedTechnician() == null ||
                !employeeId.equals(
                        warranty.getAssignedTechnician().getId()
                )) {

            throw new ApiException("غير مصرح لك");
        }

        if (warranty.getStatus() != WarrantyStatus.RECEIVED) {
            throw new ApiException(
                    "طلب الضمان ليس في حالة استلام السيارة"
            );
        }

        if (images == null || images.isEmpty()) {
            throw new ApiException(
                    "يجب إرفاق صورة واحدة على الأقل عند استلام السيارة"
            );
        }

        warrantyService.saveImages(
                warranty,
                images,
                WarrantyImageType.CAR_RECEIVED
        );

        LocalDateTime now = LocalDateTime.now();

        warranty.setStatus(WarrantyStatus.INSPECTION);
        warranty.setCustomerStatus(WarrantyCustomerStatus.VEHICLE_RECEIVED);
        warranty.setUpdatedAt(now);
        warranty.setVehicleReceived(true);

        warrantyRepo.save(warranty);

        saveWarrantyHistory(
                warranty,
                WarrantyStatus.INSPECTION,
                WarrantyCustomerStatus.VEHICLE_RECEIVED,
                employee
        );

        socketService.send(
                "/topic/warranty/" +
                        warranty.getCustomer()
                                .getUser()
                                .getId(),
                warrantyService.toWarrantyResponseDto(warranty)
        );

        socketService.send(
                "/topic/warranty-details/" +
                        warranty.getId(),
                warrantyService.toWarrantyDetailsDto(warranty)
        );

        socketService.send(
                "/topic/current-orders/" +
                        warranty.getCustomer()
                                .getUser()
                                .getId(),
                carServiceRequestService.toCurrentDto(
                        warranty.getRequest()
                )
        );

// ==========================================
// EMPLOYEE - LIST
// ==========================================

        Employee assignedTechnician =
                warranty.getAssignedTechnician();

        if (assignedTechnician != null &&
                assignedTechnician.getUser() != null) {

            socketService.send(
                    "/topic/employee-requests/" +
                            assignedTechnician.getUser().getId(),

                    requestQueryService.getMyRequests(
                            assignedTechnician,
                            null,
                            "ALL"
                    )
            );


            // ======================================
            // EMPLOYEE - WARRANTY DETAILS
            // ======================================

            socketService.send(
                    "/topic/employee-warranty-details/" +
                            warranty.getId(),

                    requestMapper.toEmployeeWarrantyDetailsDto(
                            warranty,
                            requestQueryService.getWarrantyTimeline(
                                    warranty.getId()
                            )
                    )
            );
        }


        notificationService.send(
                warranty.getCustomer().getUser(),

                NotificationType.WARRANTY_RECEIVED,
                NotificationCategory.WARRANTY,

                "تم استلام السيارة",
                "تم استلام السيارة لطلب الضمان وبدأت مرحلة الفحص يمكنك رؤيه السيارة.",
                "Car received",
                "The car was received for the warranty request and inspection has started. You can view the car.",

                NotificationActionType.OPEN_ENTITY,
                NotificationEntityType.WARRANTY,
                warranty.getId().toString(),
                NotificationSection.WARRANTY,
                "WARRANTY_RECEIVED:" + warranty.getId()
        );
    }


    @Transactional(readOnly = true)
    public EmployeeWarrantyDetailsDto getEmployeeWarrantyDetails(
            Integer warrantyId,
            Employee employee
    ) {

        WarrantyRequest warranty =
                warrantyRepo.findById(warrantyId)
                        .orElseThrow(() ->
                                new ApiException("طلب الضمان غير موجود")
                        );

        // =========================
        // Authorization
        // =========================

        if (warranty.getAssignedTechnician() == null ||
                !warranty.getAssignedTechnician()
                        .getId()
                        .equals(employee.getId())) {

            throw new ApiException("غير مصرح لك");
        }

        List<EmployeeWarrantyStatusHistoryDto> timeline =
                requestQueryService.getWarrantyTimeline(
                        warranty.getId()
                );

        return requestMapper.toEmployeeWarrantyDetailsDto(
                warranty,
                timeline
        );
    }


}
