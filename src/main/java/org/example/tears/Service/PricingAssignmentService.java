package org.example.tears.Service;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.PartsSummaryDto;
import org.example.tears.DTO.PricingEmployeeOptionDto;
import org.example.tears.Enums.*;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Employee;
import org.example.tears.Model.RequestPart;
import org.example.tears.Model.RequestStatusHistory;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.EmployeeRepository;
import org.example.tears.Repository.RequestStatusHistoryRepository;
import org.example.tears.Repository.PricingCycleRepository;
import org.example.tears.Repository.InspectionCycleRepository;
import org.example.tears.Model.PricingCycle;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PricingAssignmentService {

    // الحدود قابلة للتغيير من application.properties (القيم الافتراضية = القيم القديمة)
    @Value("${pricing.base-capacity:10}")
    private int baseCapacity;

    @Value("${pricing.capacity-increment:5}")
    private int capacityIncrement;

    @Value("${pricing.busy-threshold:8}")
    private int busyThreshold;

    private static final List<PricingStatus> ACTIVE_PRICING_STATUSES =
            List.of(
                    PricingStatus.NEW,
                    PricingStatus.PRICING,
                    PricingStatus.PURCHASING
            );

    private final EmployeeRepository employeeRepo;
    private final CarServiceRequestRepository requestRepo;
    private final RequestStatusHistoryRepository historyRepo;
    private final SocketService socketService;
    private final NotificationService notificationService;
    private final RequestQueryService requestQueryService;
    private final RequestMapper requestMapper;
    private final PartsService partsService;
    private final RepairCycleService cycleService;
    private final PricingCycleRepository cycleRepo;
    private final InspectionCycleRepository inspectionCycleRepo;

    // عرض موظفي التسعير المتاحين (الأنسب عليه recommended = true)
    @Transactional
    public List<PricingEmployeeOptionDto> getAvailablePricingEmployees(
            Integer requestId,
            Employee technician
    ) {

        CarServiceRequest request =
                getAndValidateRequest(requestId, technician);

        List<Employee> employees = getCityPricingEmployees(request);

        if (employees.isEmpty()) {
            throw new ApiException(
                    "لا يوجد موظفو تسعير نشطون في مدينتك"
            );
        }

        return buildEmployeeOptions(employees);
    }

    // اختيار موظف التسعير: يحفظ الاختيار فقط (بدون تغيير الحالة أو إشعار)
    @Transactional
    public void selectPricingEmployee(
            Integer requestId,
            Integer pricingEmployeeId,
            Employee technician
    ) {

        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        validateReadyForPricing(request, technician);

        Employee selected = resolveAvailableEmployee(
                technician,
                pricingEmployeeId,
                "موظف التسعير وصل إلى الحد الحالي للطلبات"
        );

        request.setSelectedPricingEmployee(selected);
        request.setLastUpdated(LocalDateTime.now());

        requestRepo.save(request);

        // يفعّل زر "إرسال القطع للمسعّر" في شاشة التفاصيل لحظياً
        socketService.send(
                "/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request)
        );
    }

    // ملخص ما قبل الإرسال
    @Transactional
    public PartsSummaryDto getSummary(
            Integer requestId,
            Employee technician
    ) {

        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        partsService.validateTechnician(request, technician);

        // قطع العمل فقط (بدون نسخ التقارير السابقة)
        List<RequestPart> parts = cycleService.workingParts(request.getId());

        PartsSummaryDto dto = new PartsSummaryDto();

        dto.setProblemDescription(request.getGeneralNote());
        dto.setPartsCount(parts.size());
        dto.setTotalQuantity(
                parts.stream()
                        .mapToInt(p -> p.getQuantity() == null ? 0 : p.getQuantity())
                        .sum()
        );
        dto.setTotalLabor(
                parts.stream()
                        .mapToInt(LaborCostPolicy::laborTotal)
                        .sum()
        );

        RepairCycleService.Totals totals = cycleService.calculateTotals(request, parts);
        dto.setTotalPartsPrice(parts.stream()
                .mapToDouble(p -> (p.getFinalPrice() == null ? 0 : p.getFinalPrice())
                        * (double) (p.getQuantity() == null ? 0 : p.getQuantity()))
                .sum());
        dto.setDiscountAmount(totals.discount());
        dto.setVatAmount(totals.vat());
        dto.setTotalWithVat(totals.grandTotal());

        Employee pricer = request.getSelectedPricingEmployee() != null
                ? request.getSelectedPricingEmployee()
                : request.getAssignedPricingEmployee();

        if (pricer != null) {

            dto.setPricingEmployeeId(pricer.getId());

            if (pricer.getUser() != null) {
                dto.setPricingEmployeeName(pricer.getUser().getFullName());
                dto.setPricingEmployeePhone(pricer.getUser().getPhoneNumber());
            }
        }

        dto.setCanSend(
                canSendForPricing(request)
                        && !parts.isEmpty()
                        && request.getSelectedPricingEmployee() != null
        );

        return dto;
    }

    // إرسال القطع للمسعّر المختار (بعد نافذة التأكيد)
    @Transactional
    public void sendToPricing(
            Integer requestId,
            Employee technician
    ) {

        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        validateReadyForPricing(request, technician);

        Employee chosen = request.getSelectedPricingEmployee();

        if (chosen == null) {
            throw new ApiException("يجب اختيار موظف التسعير أولاً");
        }

        // نعيد فحص التوفر لحظة الإرسال (ممكن يتغير بعد الاختيار)
        Employee selectedEmployee = resolveAvailableEmployee(
                technician,
                chosen.getId(),
                "موظف التسعير المختار لم يعد متاحاً، يرجى اختيار موظف آخر"
        );

        LocalDateTime now = LocalDateTime.now();
        StaffRequestStatus previousStatus = request.getStaffStatus();

        // دورة تسعير جديدة؛ التقرير الذي يُنشأ بعدها يرتبط بها
        int nextCycle = cycleService.currentCycle(request.getId())
                .map(c -> c.getCycleNumber() + 1)
                .orElse(1);
        PricingCycle cycle = new PricingCycle();
        cycle.setRequest(request);
        cycle.setCycleNumber(nextCycle);
        cycle.setTechnician(technician);
        cycle.setPricingEmployee(selectedEmployee);
        cycle.setStatus(PricingCycleStatus.SENT);
        cycle.setSentAt(now);
        cycle.setInspectionCycle(inspectionCycleRepo
                .findTopByRequest_IdOrderByCycleNumberDesc(request.getId()).orElse(null));
        cycleRepo.save(cycle);

        request.setAssignedPricingEmployee(selectedEmployee);
        request.setSelectedPricingEmployee(null);
        request.setCurrentEmployee(selectedEmployee);
        request.setStaffStatus(StaffRequestStatus.PRICING);
        request.setPricingStatus(PricingStatus.NEW);
        request.setPricingAt(now);
        request.setLastUpdated(now);

        requestRepo.save(request);

        saveHistory(request, technician.getId(), previousStatus);

        // تحديث قائمة طلبات موظف التسعير
        socketService.send(
                "/topic/pricing-requests/" +
                        selectedEmployee.getUser().getId(),
                partsService.getMyPricingRequests(selectedEmployee)
        );

        // تحديث عدد الطلبات
        socketService.send(
                "/topic/employee-request-count/" +
                        selectedEmployee.getUser().getId(),
                requestQueryService.getMyNewRequestsCount(selectedEmployee)
        );

        // تحديث شاشة الفني (تفاصيل الطلب + القائمة) لحظياً
        socketService.send(
                "/topic/employee-request-details/" + request.getId(),
                requestMapper.toEmployeeDetailsDto(request)
        );

        if (technician.getUser() != null) {

            socketService.send(
                    "/topic/employee-requests/" +
                            technician.getUser().getId(),
                    requestQueryService.getMyRequests(
                            technician,
                            null,
                            "ALL"
                    )
            );
        }

        // إرسال الإشعار
        notificationService.sendForRequest(
                selectedEmployee.getUser(),
                NotificationType.REQUEST_ASSIGNED,
                NotificationCategory.REQUEST,
                request,
                "تم إسناد طلب جديد للتسعير",
                "تم إسناد الطلب رقم #" + NotificationService.orderRef(request) +
                        " إليك للتسعير.",
                "New request assigned for pricing",
                "Request #" + NotificationService.orderRef(request) + " has been assigned to you for pricing.",
                "PRICING_ASSIGNED:" + request.getId() + ":" + selectedEmployee.getId()
        );
    }

    // قديم: اختيار + إرسال بخطوة وحدة (للتوافق مع نسخة التطبيق الحالية)
    @Deprecated
    @Transactional
    public void assignPricingEmployee(
            Integer requestId,
            Integer pricingEmployeeId,
            Employee technician
    ) {
        selectPricingEmployee(requestId, pricingEmployeeId, technician);
        sendToPricing(requestId, technician);
    }

    // جلب الطلب والتحقق من صلاحيته لعرض الموظفين
    private CarServiceRequest getAndValidateRequest(
            Integer requestId,
            Employee technician
    ) {

        CarServiceRequest request = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        validateReadyForPricing(request, technician);

        return request;
    }

    // الفني مسند + المرحلة تسجيل القطع + فيه قطع مسجلة
    private void validateReadyForPricing(
            CarServiceRequest request,
            Employee technician
    ) {

        partsService.validateTechnician(request, technician);

        // PARTS_REGISTERING: الإرسال الأول. REPORT_WRITING: إعادة التسعير بعد مراجعة الفني
        // (مثلاً أضاف قطعة جديدة غير مسعّرة) ما دام العميل لم يعتمد التقرير.
        if (!canSendForPricing(request)) {
            throw new ApiException(
                    "يجب أن يكون الطلب في مرحلة تسجيل القطع أو مراجعة التسعير قبل موافقة العميل"
            );
        }

        if (cycleService.workingParts(request.getId()).isEmpty()) {
            throw new ApiException("يجب تسجيل القطع أولاً");
        }
    }

    private boolean canSendForPricing(CarServiceRequest request) {
        StaffRequestStatus status = request.getStaffStatus();
        if (status == StaffRequestStatus.PARTS_REGISTERING) {
            return true;
        }
        return status == StaffRequestStatus.REPORT_WRITING
                && !cycleService.isLatestReportApproved(request.getId());
    }

    // قفل موظفي التسعير في المدينة والتأكد أن الموظف المطلوب موجود ونشط ومتاح
    private Employee resolveAvailableEmployee(
            Employee technician,
            Integer pricingEmployeeId,
            String unavailableMessage
    ) {

        EmployeeCity city = technician.getCity();

        if (city == null) {
            throw new ApiException("مدينة موظف الصيانة غير محددة");
        }

        List<Employee> employees =
                employeeRepo.findPricingEmployeesForUpdate(
                        EmployeeRole.PRICING,
                        city,
                        UserStatus.ACTIVE
                );

        if (employees.isEmpty()) {
            throw new ApiException(
                    "لا يوجد موظفو تسعير نشطون في مدينتك"
            );
        }

        Employee selectedEmployee = employees.stream()
                .filter(e -> e.getId().equals(pricingEmployeeId))
                .findFirst()
                .orElseThrow(() -> new ApiException(
                        "موظف التسعير غير موجود في مدينتك أو غير نشط"
                ));

        PricingEmployeeOptionDto option = buildEmployeeOptions(employees)
                .stream()
                .filter(o -> o.getEmployeeId().equals(pricingEmployeeId))
                .findFirst()
                .orElseThrow(() ->
                        new ApiException("موظف التسعير غير متاح"));

        if (!option.isAvailable()) {
            throw new ApiException(unavailableMessage);
        }

        return selectedEmployee;
    }

    // جلب موظفي التسعير حسب مدينة موظف الصيانة
    private List<Employee> getCityPricingEmployees(
            CarServiceRequest request
    ) {

        Employee technician = request.getAssignedTechnician();

        if (technician == null || technician.getCity() == null) {
            throw new ApiException("مدينة موظف الصيانة غير محددة");
        }

        return employeeRepo.findByEmployeeRoleAndCityAndUser_Status(
                EmployeeRole.PRICING,
                technician.getCity(),
                UserStatus.ACTIVE
        );
    }

    // حساب عدد الطلبات والحد الحالي وترتيب الموظفين
    private List<PricingEmployeeOptionDto> buildEmployeeOptions(
            List<Employee> employees
    ) {

        if (employees.isEmpty()) {
            return List.of();
        }

        List<EmployeeLoad> loads = employees.stream()
                .map(employee -> new EmployeeLoad(
                        employee,
                        requestRepo.countByAssignedPricingEmployee_IdAndPricingStatusIn(
                                employee.getId(),
                                ACTIVE_PRICING_STATUSES
                        )
                ))
                .toList();

        int step = Math.max(1, capacityIncrement);
        int capacityLimit = Math.max(1, baseCapacity);

        while (allEmployeesReachedLimit(loads, capacityLimit)) {
            capacityLimit += step;
        }

        final int currentCapacityLimit = capacityLimit;

        List<PricingEmployeeOptionDto> options = loads.stream()
                .sorted(Comparator
                        .comparingLong(EmployeeLoad::activeRequests)
                        .thenComparing(load -> load.employee().getId()))
                .map(load -> toDto(load, currentCapacityLimit))
                .toList();

        // الأنسب = أول موظف متاح (الأقل طلبات)
        options.stream()
                .filter(PricingEmployeeOptionDto::isAvailable)
                .findFirst()
                .ifPresent(option -> option.setRecommended(true));

        return options;
    }

    // التحقق هل جميع موظفي المدينة وصلوا للحد
    private boolean allEmployeesReachedLimit(
            List<EmployeeLoad> loads,
            int capacityLimit
    ) {

        return loads.stream().allMatch(
                load -> load.activeRequests() >= capacityLimit
        );
    }

    // تحويل بيانات الموظف إلى DTO
    private PricingEmployeeOptionDto toDto(
            EmployeeLoad load,
            int capacityLimit
    ) {

        long count = load.activeRequests();

        PricingEmployeeOptionDto dto =
                new PricingEmployeeOptionDto();

        dto.setEmployeeId(load.employee().getId());
        dto.setEmployeeName(load.employee().getUser().getFullName());
        dto.setPhoneNumber(load.employee().getUser().getPhoneNumber());
        dto.setActiveRequests(count);
        dto.setCapacityLimit(capacityLimit);
        dto.setAvailable(count < capacityLimit);

        if (count >= capacityLimit) {
            dto.setAvailabilityStatus("غير متاح");
        } else if (count >= busyThreshold) {
            dto.setAvailabilityStatus("مشغول");
        } else {
            dto.setAvailabilityStatus("متاح");
        }

        return dto;
    }

    // سجل تغيّر الحالة (نفس اللي يسويه RequestWorkflowService.saveHistory)
    private void saveHistory(
            CarServiceRequest request,
            Integer employeeId,
            StaffRequestStatus previousStatus
    ) {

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

    // بيانات الموظف وعدد طلباته النشطة
    private record EmployeeLoad(
            Employee employee,
            long activeRequests
    ) {}
}
