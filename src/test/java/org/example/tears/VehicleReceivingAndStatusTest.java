package org.example.tears;

import jakarta.persistence.EntityManager;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.AdminRequestStatusOverrideDto;
import org.example.tears.DTO.VehicleReceivingUploadResultDto;
import org.example.tears.Enums.CustomerRequestStatus;
import org.example.tears.Enums.PricingStatus;
import org.example.tears.Enums.StaffRequestStatus;
import org.example.tears.Enums.WorkflowStage;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * دورة استلام السيارة: NEW (رفع الصور على دفعات) -> RECEIVED (تلقائيًا عند 5 صور محفوظة)
 * -> INSPECTION_IN_PROGRESS (بدء الفحص).
 *
 * VehicleReceivingImageService حقيقية هنا؛ فقط التخزين وقاعدة البيانات محاكاة،
 * وجدول request_image ممثل بقائمة في الذاكرة حتى يكون العد مبنيًا على الصفوف المحفوظة فعليًا.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VehicleReceivingAndStatusTest {

    private static final int REQUEST_ID = 12;
    private static final int TECHNICIAN_ID = 7;
    private static final int OTHER_EMPLOYEE_ID = 99;

    @Mock CarServiceRequestRepository requestRepo;
    @Mock EmployeeRepository employeeRepo;
    @Mock RequestNoteRepository noteRepo;
    @Mock RequestReportRepository reportRepo;
    @Mock RequestApprovalRepository approvalRepo;
    @Mock RequestStatusHistoryRepository historyRepo;
    @Mock WarrantyStatusHistoryRepository warrantyHistoryRepo;
    @Mock NotificationService notificationService;
    @Mock RequestImageRepository imageRepo;
    @Mock SocketService socketService;
    @Mock VehicleReceivingImageService unusedReceivingMock;
    @Mock WarrantyRepository warrantyRepo;
    @Mock WarrantyService warrantyService;
    @Mock RequestApprovalService requestApprovalService;
    @Mock CarServiceRequestService carServiceRequestService;
    @Mock RequestQueryService requestQueryService;
    @Mock org.example.tears.Mapper.RequestMapper requestMapper;
    @Mock EntityManager entityManager;
    @Mock FileStorageService storage;
    @Mock org.example.tears.Service.PartPaymentService partPaymentService;
    @Mock org.example.tears.Service.RepairFlowService repairFlowService;

    @Mock org.example.tears.Service.RealtimeEventService realtimeEvents;


    @InjectMocks RequestWorkflowService workflowService;

    private VehicleReceivingImageService receivingImageService;
    private final List<RequestImage> persistedImages = new ArrayList<>();
    private final AtomicInteger fileCounter = new AtomicInteger();
    private CarServiceRequest request;

    @BeforeEach
    void setUp() {
        receivingImageService = new VehicleReceivingImageService(requestRepo, imageRepo, storage);
        ReflectionTestUtils.setField(workflowService, "receivingImageService", receivingImageService);

        request = newRequest();
        when(requestRepo.findById(REQUEST_ID)).thenAnswer(i -> Optional.of(request));
        when(requestRepo.findByIdForUpdate(REQUEST_ID)).thenAnswer(i -> Optional.of(request));
        when(employeeRepo.findById(TECHNICIAN_ID))
                .thenAnswer(i -> Optional.of(request.getAssignedTechnician()));

        // التخزين: الملفات التي يبدأ اسمها بـ "fail" تفشل كما يفشل القرص/الشبكة.
        when(storage.saveFile(any(MultipartFile.class), eq("receipts"))).thenAnswer(i -> {
            MultipartFile file = i.getArgument(0);
            if (file.getOriginalFilename() != null && file.getOriginalFilename().startsWith("fail")) {
                throw new ApiException("disk error");
            }
            return "https://files/receipts/" + fileCounter.incrementAndGet() + ".jpg";
        });

        // request_image: الحفظ يضيف صفًا، والعد يقرأ الصفوف المحفوظة فقط.
        when(imageRepo.saveAndFlush(any(RequestImage.class))).thenAnswer(i -> {
            RequestImage image = i.getArgument(0);
            image.setId(persistedImages.size() + 1);
            persistedImages.add(image);
            return image;
        });
        when(imageRepo.countByRequest_IdAndUploadedAtStatus(eq(REQUEST_ID), any()))
                .thenAnswer(i -> persistedImages.stream()
                        .filter(img -> img.getRequest().getId().equals(i.getArgument(0)))
                        .filter(img -> img.getUploadedAtStatus() == i.getArgument(1))
                        .count());
    }

    // 1. طلب NEW يسمح برفع الصور
    @Test
    void newRequestAllowsReceivingImageUpload() {
        VehicleReceivingUploadResultDto result = upload("front.jpg");

        assertEquals(1, result.getSavedCount());
        assertEquals(1, result.getSessionImageCount());
        assertEquals(1, persistedImages.size());
        assertEquals("NEW", result.getStaffStatus());
    }

    // 2. رفع صورة أو صورتين لا يغير الحالة من NEW
    @Test
    void oneOrTwoImagesKeepRequestNew() {
        upload("one.jpg");
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());

        VehicleReceivingUploadResultDto result = upload("two.jpg");

        assertEquals(2, result.getSessionImageCount());
        assertFalse(result.isReadyToComplete());
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.REQUEST_CREATED, request.getCustomerStatus());
        verify(historyRepo, never()).save(any());
        verify(notificationService, never()).send(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    // 3. رفع أربع صور لا يسمح بإكمال الاستلام (من أي مسار)
    @Test
    void fourImagesCannotCompleteReceivingThroughAnyEndpoint() {
        upload("1.jpg", "2.jpg", "3.jpg", "4.jpg");

        assertThrows(ApiException.class,
                () -> workflowService.completeVehicleReceiving(REQUEST_ID, TECHNICIAN_ID, null));
        assertThrows(ApiException.class,
                () -> workflowService.updateStatus(REQUEST_ID, StaffRequestStatus.RECEIVED, TECHNICIAN_ID, null));
        VehicleReceivingUploadResultDto noNewImages =
                workflowService.receiveCar(REQUEST_ID, TECHNICIAN_ID, null, null);

        assertFalse(noNewImages.isReadyToComplete());
        assertEquals(4, noNewImages.getSessionImageCount());
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());
        assertNull(request.getReceivedAt());
        verify(historyRepo, never()).save(any());
    }

    // 4. خمس صور محفوظة تنقل الطلب تلقائيًا إلى RECEIVED
    @Test
    void fiveSavedImagesAutomaticallyMoveRequestToReceived() {
        VehicleReceivingUploadResultDto result = upload("1.jpg", "2.jpg", "3.jpg", "4.jpg", "5.jpg");

        assertTrue(result.isReadyToComplete());
        assertEquals(5, result.getSessionImageCount());
        assertEquals("RECEIVED", result.getStaffStatus());
        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.CAR_RECEIVED, request.getCustomerStatus());
        assertEquals(WorkflowStage.RECEIVED, request.getStage());
        assertNotNull(request.getReceivedAt());
        verify(historyRepo, times(1)).save(argThat(h ->
                h.getPreviousStaffStatus() == StaffRequestStatus.NEW
                        && h.getStaffStatus() == StaffRequestStatus.RECEIVED));
        // لا ينتقل مباشرة إلى الفحص
        assertNotEquals(StaffRequestStatus.INSPECTION_IN_PROGRESS, request.getStaffStatus());
    }

    // 5. فشل رفع صورة لا يحتسبه النظام
    @Test
    void failedImageIsNotCounted() {
        VehicleReceivingUploadResultDto result =
                upload("1.jpg", "2.jpg", "3.jpg", "4.jpg", "fail-5.jpg");

        assertEquals(4, result.getSavedCount());
        assertEquals(1, result.getFailedCount());
        assertEquals(1, result.getFailures().size());
        assertEquals(4, result.getSessionImageCount());
        assertEquals(4, persistedImages.size());
        assertFalse(result.isReadyToComplete());
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());
    }

    // 5-ب. ملف غير صورة أو فارغ يُرفض ولا يُحتسب
    @Test
    void invalidFilesAreRejectedAndNotCounted() {
        MockMultipartFile pdf = new MockMultipartFile("images", "doc.pdf", "application/pdf", new byte[]{1});
        MockMultipartFile empty = new MockMultipartFile("images", "empty.jpg", "image/jpeg", new byte[0]);

        VehicleReceivingUploadResultDto result = workflowService.uploadReceivingImages(
                REQUEST_ID, TECHNICIAN_ID, List.of(pdf, empty, image("ok.jpg")));

        assertEquals(1, result.getSavedCount());
        assertEquals(2, result.getFailedCount());
        assertEquals(1, result.getSessionImageCount());
    }

    // 6. الرفع على دفعات يحتفظ بجميع الصور السابقة
    @Test
    void batchesKeepAllPreviouslySavedImages() {
        upload("1.jpg", "2.jpg");
        List<String> firstUrls = persistedImages.stream().map(RequestImage::getImageUrl).toList();
        upload("3.jpg", "4.jpg");
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());
        VehicleReceivingUploadResultDto last = upload("5.jpg");

        assertEquals(5, persistedImages.size());
        assertEquals(5, last.getSessionImageCount());
        assertTrue(persistedImages.stream().map(RequestImage::getImageUrl).toList().containsAll(firstUrls));
        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());
        verify(imageRepo, never()).delete(any());
        verify(imageRepo, never()).deleteAll(any());
        verify(imageRepo, never()).deleteById(any());
    }

    // 7. تكرار طلب الرفع لا يحتسب صورة غير محفوظة
    @Test
    void retryingAFailedUploadOnlyCountsTheSuccessfulAttempt() {
        upload("1.jpg", "2.jpg", "3.jpg", "4.jpg");
        VehicleReceivingUploadResultDto failedAttempt = upload("fail-retry.jpg");
        assertEquals(4, failedAttempt.getSessionImageCount());
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());

        VehicleReceivingUploadResultDto failedAgain = upload("fail-retry.jpg");
        assertEquals(4, failedAgain.getSessionImageCount());
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());

        VehicleReceivingUploadResultDto successfulRetry = upload("retry.jpg");
        assertEquals(5, successfulRetry.getSessionImageCount());
        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());
    }

    // 7-ب. تكرار الإكمال/الرفع بعد RECEIVED لا يكرر الانتقال أو السجل
    @Test
    void repeatedRequestsAfterReceivedDoNotRepeatTheTransition() {
        upload("1.jpg", "2.jpg", "3.jpg", "4.jpg", "5.jpg");
        workflowService.completeVehicleReceiving(REQUEST_ID, TECHNICIAN_ID, null);
        upload("6.jpg");

        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());
        assertEquals(6, persistedImages.size());
        verify(historyRepo, times(1)).save(any());
    }

    // 8. لا ينتقل الطلب إلى INSPECTION_IN_PROGRESS قبل اكتمال الاستلام
    @Test
    void inspectionCannotStartBeforeReceivingIsComplete() {
        upload("1.jpg", "2.jpg", "3.jpg", "4.jpg");

        assertThrows(ApiException.class, () -> workflowService.updateStatus(
                REQUEST_ID, StaffRequestStatus.INSPECTION_IN_PROGRESS, TECHNICIAN_ID, null));
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());

        // حتى مع خمس صور: من NEW لا يُسمح بالقفز مباشرة إلى الفحص
        upload("5.jpg");
        request.setStaffStatus(StaffRequestStatus.NEW);
        assertThrows(ApiException.class, () -> workflowService.updateStatus(
                REQUEST_ID, StaffRequestStatus.INSPECTION_IN_PROGRESS, TECHNICIAN_ID, null));
        assertNull(request.getInspectionAt());
    }

    // 8-ب. طلب قديم في RECEIVED بدون 5 صور محفوظة لا يبدأ الفحص
    @Test
    void legacyReceivedRequestWithoutFivePhotosCannotStartInspection() {
        request.setStaffStatus(StaffRequestStatus.RECEIVED);
        upload("1.jpg", "2.jpg");

        assertThrows(ApiException.class, () -> workflowService.updateStatus(
                REQUEST_ID, StaffRequestStatus.INSPECTION_IN_PROGRESS, TECHNICIAN_ID, null));
        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());

        upload("3.jpg", "4.jpg", "5.jpg");
        workflowService.updateStatus(REQUEST_ID, StaffRequestStatus.INSPECTION_IN_PROGRESS, TECHNICIAN_ID, null);
        assertEquals(StaffRequestStatus.INSPECTION_IN_PROGRESS, request.getStaffStatus());
    }

    // 9. بعد إتمام الاستلام يمكن بدء الفحص
    @Test
    void afterReceivingInspectionCanStart() {
        upload("1.jpg", "2.jpg", "3.jpg", "4.jpg", "5.jpg");
        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());

        workflowService.updateStatus(REQUEST_ID, StaffRequestStatus.INSPECTION_IN_PROGRESS, TECHNICIAN_ID, null);

        assertEquals(StaffRequestStatus.INSPECTION_IN_PROGRESS, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.CAR_INSPECTION, request.getCustomerStatus());
        assertNotNull(request.getInspectionAt());
        // صور الاستلام باقية بعد بدء الفحص
        assertEquals(5, persistedImages.size());
        assertEquals(5, receivingImageService.countSavedReceivingImages(REQUEST_ID));
    }

    // 9-ب. PUT /status إلى RECEIVED يستخدم نفس شرط الصور
    @Test
    void manualStatusUpdateToReceivedUsesTheSamePhotoRule() {
        persistDirectly(5);

        workflowService.updateStatus(REQUEST_ID, StaffRequestStatus.RECEIVED, TECHNICIAN_ID, null);

        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.CAR_RECEIVED, request.getCustomerStatus());
    }

    // 10. موظف غير مخول لا ينفذ أي عملية استلام
    @Test
    void unauthorizedEmployeeCannotPerformReceivingOperations() {
        assertThrows(ApiException.class, () -> workflowService.uploadReceivingImages(
                REQUEST_ID, OTHER_EMPLOYEE_ID, List.of(image("x.jpg"))));
        assertThrows(ApiException.class, () -> workflowService.receiveCar(
                REQUEST_ID, OTHER_EMPLOYEE_ID, null, List.of(image("x.jpg"))));
        assertThrows(ApiException.class, () -> workflowService.completeVehicleReceiving(
                REQUEST_ID, OTHER_EMPLOYEE_ID, null));

        persistDirectly(5);
        assertThrows(ApiException.class, () -> workflowService.updateStatus(
                REQUEST_ID, StaffRequestStatus.RECEIVED, OTHER_EMPLOYEE_ID, null));
        request.setStaffStatus(StaffRequestStatus.RECEIVED);
        assertThrows(ApiException.class, () -> workflowService.updateStatus(
                REQUEST_ID, StaffRequestStatus.INSPECTION_IN_PROGRESS, OTHER_EMPLOYEE_ID, null));

        verify(storage, never()).saveFile(any(), any());
        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());
        verify(historyRepo, never()).save(any());
    }

    @Test
    void requestWithoutAssignedTechnicianRejectsUploads() {
        request.setAssignedTechnician(null);
        assertThrows(ApiException.class, () -> workflowService.uploadReceivingImages(
                REQUEST_ID, TECHNICIAN_ID, List.of(image("x.jpg"))));
        verify(storage, never()).saveFile(any(), any());
    }

    @Test
    void uploadsAreRejectedAfterInspectionStarted() {
        request.setStaffStatus(StaffRequestStatus.INSPECTION_IN_PROGRESS);
        assertThrows(ApiException.class, () -> workflowService.uploadReceivingImages(
                REQUEST_ID, TECHNICIAN_ID, List.of(image("late.jpg"))));
        verify(storage, never()).saveFile(any(), any());
    }

    @Test
    void adminOverrideCannotSkipReceivingPhotos() {
        AdminRequestManagementService admin = new AdminRequestManagementService(
                requestRepo, historyRepo, noteRepo, notificationService, socketService,
                carServiceRequestService, mock(AdminRequestReportService.class), receivingImageService, mock(RealtimeEventService.class));
        AdminRequestStatusOverrideDto dto = new AdminRequestStatusOverrideDto();
        dto.setStatus(StaffRequestStatus.INSPECTION_IN_PROGRESS);
        dto.setReason("skip");
        User adminUser = new User();
        adminUser.setId(1);
        persistDirectly(3);

        assertThrows(ApiException.class, () -> admin.overrideStatus(REQUEST_ID, dto, adminUser));
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());

        persistDirectly(2);
        admin.overrideStatus(REQUEST_ID, dto, adminUser);
        assertEquals(StaffRequestStatus.INSPECTION_IN_PROGRESS, request.getStaffStatus());
    }

    // ===== اختبارات سابقة لمراحل لاحقة (محفوظة كما كانت) =====

    @Test
    void repairStartsOnlyAfterApprovedPartsArePaid() {
        request.setStaffStatus(StaffRequestStatus.REPORT_WRITING);
        request.setFinalPaid(false);
        RequestReport report = new RequestReport();
        report.setId(30);
        RequestApproval approval = new RequestApproval();
        when(reportRepo.findByRequest_IdAndLatestTrue(REQUEST_ID)).thenReturn(Optional.of(report));
        when(approvalRepo.findByReport_Id(30)).thenReturn(Optional.of(approval));
        RequestPart part = new RequestPart();
        part.setId(77);
        // أولًا: القطعة معتمدة لكنها غير مدفوعة، ثم: معتمدة ومدفوعة
        when(partPaymentService.partStates(report)).thenReturn(
                List.of(new org.example.tears.Service.PartPaymentService.PartState(part, null,
                        org.example.tears.Enums.PartDecision.APPROVED, false,
                        org.example.tears.Enums.PartPaymentStatus.UNPAID, null)),
                List.of(new org.example.tears.Service.PartPaymentService.PartState(part, null,
                        org.example.tears.Enums.PartDecision.APPROVED, false,
                        org.example.tears.Enums.PartPaymentStatus.PAID, LocalDateTime.now())));

        assertThrows(ApiException.class, () -> workflowService.updateStatus(
                REQUEST_ID, StaffRequestStatus.REPAIRING, TECHNICIAN_ID, null));
        assertEquals(StaffRequestStatus.REPORT_WRITING, request.getStaffStatus());

        request.setFinalPaid(true);
        workflowService.updateStatus(REQUEST_ID, StaffRequestStatus.REPAIRING, TECHNICIAN_ID, null);

        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.UNDER_REPAIR, request.getCustomerStatus());
    }

    @Test
    void deliveryInProgressUpdatesCustomerStatus() {
        request.setStaffStatus(StaffRequestStatus.TESTING);

        workflowService.updateStatus(REQUEST_ID, StaffRequestStatus.DELIVERY_IN_PROGRESS, TECHNICIAN_ID, null);

        assertEquals(StaffRequestStatus.DELIVERY_IN_PROGRESS, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.READY_FOR_DELIVERY, request.getCustomerStatus());
    }

    // ===== حد الصور (5 أساسية + 5 اختيارية) وحذف الصور =====

    @Test
    void receivingImagesAreCappedAtFiveRequiredPlusFiveOptional() {
        VehicleReceivingUploadResultDto first = upload("1.jpg", "2.jpg", "3.jpg", "4.jpg", "5.jpg",
                "6.jpg", "7.jpg", "8.jpg", "9.jpg", "10.jpg", "11.jpg");

        assertEquals(10, first.getSavedCount());
        assertEquals(1, first.getFailedCount());
        assertTrue(first.getFailures().get(0).contains(VehicleReceivingImageService.MAX_IMAGES_MESSAGE));
        assertEquals(10, persistedImages.size());

        ApiException e = assertThrows(ApiException.class, () -> upload("12.jpg"));
        assertEquals(VehicleReceivingImageService.MAX_IMAGES_MESSAGE, e.getMessage());
        assertEquals(10, persistedImages.size());
    }

    @Test
    void anyImageCanBeDeletedBeforeReceivingIsConfirmed() {
        stubImageLookupAndDelete();
        upload("front.jpg", "back.jpg", "side.jpg");
        String firstUrl = persistedImages.get(0).getImageUrl();
        assertEquals(firstUrl, request.getReceivedImageUrl());

        long remaining = workflowService.deleteReceivingImage(REQUEST_ID, 1, TECHNICIAN_ID);

        assertEquals(2, remaining);
        assertEquals(StaffRequestStatus.NEW, request.getStaffStatus());
        assertNotEquals(firstUrl, request.getReceivedImageUrl());
        assertNotNull(request.getReceivedImageUrl());
    }

    @Test
    void afterReceivingOnlyOptionalImagesCanBeDeleted() {
        stubImageLookupAndDelete();
        upload("1.jpg", "2.jpg", "3.jpg", "4.jpg", "5.jpg", "6.jpg");
        assertEquals(StaffRequestStatus.RECEIVED, request.getStaffStatus());

        assertEquals(5, workflowService.deleteReceivingImage(REQUEST_ID, 6, TECHNICIAN_ID));

        assertThrows(ApiException.class,
                () -> workflowService.deleteReceivingImage(REQUEST_ID, 5, TECHNICIAN_ID));
        assertEquals(5, persistedImages.size());
    }

    @Test
    void onlyTheAssignedTechnicianCanDeleteAnImageOfThisRequest() {
        stubImageLookupAndDelete();
        upload("1.jpg");

        assertThrows(ApiException.class,
                () -> workflowService.deleteReceivingImage(REQUEST_ID, 1, OTHER_EMPLOYEE_ID));
        assertThrows(ApiException.class,
                () -> workflowService.deleteReceivingImage(REQUEST_ID, 404, TECHNICIAN_ID));
        assertEquals(1, persistedImages.size());
    }

    private void stubImageLookupAndDelete() {
        when(imageRepo.findById(anyInt())).thenAnswer(i -> persistedImages.stream()
                .filter(img -> img.getId() != null && img.getId().equals(i.getArgument(0)))
                .findFirst());
        doAnswer(i -> {
            persistedImages.remove((RequestImage) i.getArgument(0));
            return null;
        }).when(imageRepo).delete(any(RequestImage.class));
        when(imageRepo.findByRequest_Id(REQUEST_ID)).thenAnswer(i -> new ArrayList<>(persistedImages));
    }

    // ===== helpers =====

    private VehicleReceivingUploadResultDto upload(String... names) {
        List<MultipartFile> files = new ArrayList<>();
        for (String name : names) files.add(image(name));
        return workflowService.uploadReceivingImages(REQUEST_ID, TECHNICIAN_ID, files);
    }

    private void persistDirectly(int count) {
        for (int i = 0; i < count; i++) {
            RequestImage img = new RequestImage();
            img.setRequest(request);
            img.setImageUrl("https://files/legacy/" + i + ".jpg");
            img.setUploadedAtStatus(VehicleReceivingImageService.RECEIVING_IMAGE_TAG);
            img.setUploadedAt(LocalDateTime.now());
            persistedImages.add(img);
        }
    }

    private CarServiceRequest newRequest() {
        User user = new User();
        Customer customer = new Customer();
        customer.setId(4);
        customer.setUser(user);
        user.setCustomer(customer);
        Employee employee = new Employee();
        employee.setId(TECHNICIAN_ID);
        CarServiceRequest r = new CarServiceRequest();
        r.setId(REQUEST_ID);
        r.setCustomer(customer);
        r.setAssignedTechnician(employee);
        r.setStaffStatus(StaffRequestStatus.NEW);
        r.setCustomerStatus(CustomerRequestStatus.REQUEST_CREATED);
        r.setStage(WorkflowStage.ASSIGNED);
        r.setCreatedAt(LocalDateTime.now().minusHours(1));
        r.setPricingStatus(PricingStatus.NEW);
        return r;
    }

    private MockMultipartFile image(String name) {
        return new MockMultipartFile("images", name, "image/jpeg", new byte[]{1, 2, 3});
    }
}
