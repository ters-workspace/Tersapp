package org.example.tears.Service;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Enums.*;
import org.example.tears.Mapper.PricingRequestMapper;
import org.example.tears.Mapper.RequestMapper;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Employee;
import org.example.tears.Model.RequestPart;
import org.example.tears.Model.RequestNote;
import org.example.tears.Model.RequestStatusHistory;
import org.example.tears.Repository.RequestStatusHistoryRepository;
import org.example.tears.Enums.RequestNoteType;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.RequestPartRepository;
import org.example.tears.Repository.RequestNoteRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PartsService {

    private static final int NOTE_MIN = 10;
    private static final int NOTE_MAX = 250;

    private final RequestPartRepository partRepo;
    private final CarServiceRequestRepository requestRepo;
    private final RequestMapper requestMapper;
    private final PricingRequestMapper pricingRequestMapper;
    private final SocketService socketService;
    private final RequestNoteRepository noteRepo;
    private final RepairCycleService cycleService;
    private final RequestStatusHistoryRepository historyRepo;
    private final RepairFlowService repairFlowService;


    // =========================
    // إضافة قطع (موظف الصيانة بعد الفحص)
    // =========================
    @Transactional
    public void addParts(Integer requestId, AddPartsDto dto, Employee technician) {

        CarServiceRequest req = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        validateTechnician(req, technician);

        StaffRequestStatus status = req.getStaffStatus();
        // INSPECTION_IN_PROGRESS: انتهاء الفحص وبدء تسجيل القطع
        // REPAIRING: قطع إضافية أثناء الإصلاح (سلوك سابق) تبدأ دورة تسجيل جديدة
        boolean startsRegistration = status == StaffRequestStatus.INSPECTION_IN_PROGRESS
                || status == StaffRequestStatus.REPAIRING;
        if (!startsRegistration) {
            cycleService.assertPartsEditable(req);
        }
        if (status == StaffRequestStatus.REPAIRING) {
            // طلب قديم دُفع تقريره كاملًا: تُسجَّل قطعه الحالية مدفوعة قبل بدء دورة القطع الإضافية
            cycleService.backfillLegacyFullPayment(req);
            // قطع إضافية أثناء الإصلاح: تُغلق دورة الإصلاح الحالية (تبقى فواتيرها وسجلاتها) وتبدأ دورة قطع جديدة
            repairFlowService.closeRepairCycleForNewParts(req.getId());
        }

        // الملاحظة العامة (وصف المشكلة): إجبارية في أول مرة فقط،
        // وبعدها اختيارية (تُرسل فقط إذا أراد الفني تغييرها)
        String generalNote = dto.getGeneralNote() == null
                ? ""
                : dto.getGeneralNote().trim();

        if (generalNote.isEmpty()) {

            if (req.getGeneralNote() == null || req.getGeneralNote().isBlank()) {
                throw new ApiException("الملاحظة العامة مطلوبة");
            }

        } else {
            validateNote(generalNote, "الملاحظة العامة");
        }

        if (dto.getParts() == null || dto.getParts().isEmpty()) {
            throw new ApiException("يجب إضافة قطعة واحدة على الأقل");
        }

        // نتحقق من كل القطع أولاً ثم نحفظ
        for (PartDto p : dto.getParts()) {
            validatePart(p);
            if (p.getFinalPrice() != null) {
                throw new ApiException("تسعير القطع الجديدة من مسؤولية موظف التسعير");
            }
        }

        if (startsRegistration) {
            StaffRequestStatus previous = status;
            req.setStaffStatus(StaffRequestStatus.PARTS_REGISTERING);
            req.setPartsRegisteredAt(LocalDateTime.now());
            saveHistory(req, technician.getId(), previous);
        }

        for (PartDto p : dto.getParts()) {

            RequestPart part = new RequestPart();
            part.setRequest(req);
            applyPart(part, p);
            part.setPriced(false);

            partRepo.save(part);
            cycleService.recordPartChange(req, part.getId(), PartChangeAction.ADDED,
                    technician, null, RepairCycleService.describe(part));
        }

        if (!generalNote.isEmpty()) {
            req.setGeneralNote(generalNote);
        }

        req.setLastUpdated(LocalDateTime.now());

        requestRepo.save(req);

        pushEmployeeDetails(req);
    }


    // =========================
    // تعديل قطعة (قبل موافقة العميل)
    // =========================
    @Transactional
    public void updatePart(
            Integer requestId,
            Integer partId,
            PartDto dto,
            Employee technician
    ) {

        CarServiceRequest req = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        validateTechnician(req, technician);
        cycleService.assertPartsEditable(req);

        RequestPart part = findWorkingPart(req, partId);
        String before = RepairCycleService.describe(part);

        validatePart(dto);

        boolean priceChanged = dto.getFinalPrice() != null
                && !dto.getFinalPrice().equals(part.getFinalPrice());
        if (priceChanged) {
            // تعديل السعر مسموح لموظف الصيانة فقط بعد التسعير (مرحلة المراجعة)
            if (req.getStaffStatus() != StaffRequestStatus.REPORT_WRITING) {
                throw new ApiException("لا يمكن تعديل السعر قبل انتهاء التسعير");
            }
            if (dto.getFinalPrice() < 0) {
                throw new ApiException("سعر القطعة غير صحيح");
            }
        }

        applyPart(part, dto);
        if (priceChanged) {
            part.setFinalPrice(dto.getFinalPrice());
            part.setPriced(true);
        }

        partRepo.save(part);
        cycleService.recordPartChange(req, part.getId(), PartChangeAction.UPDATED,
                technician, before, RepairCycleService.describe(part));

        req.setLastUpdated(LocalDateTime.now());
        requestRepo.save(req);

        pushEmployeeDetails(req);
    }


    // =========================
    // حذف قطعة عمل (قبل موافقة العميل؛ نسخ التقارير لا تُمس)
    // =========================
    @Transactional
    public void deletePart(
            Integer requestId,
            Integer partId,
            Employee technician
    ) {

        CarServiceRequest req = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        validateTechnician(req, technician);
        cycleService.assertPartsEditable(req);

        RequestPart part = findWorkingPart(req, partId);
        String before = RepairCycleService.describe(part);

        partRepo.delete(part);
        partRepo.flush();
        cycleService.recordPartChange(req, partId, PartChangeAction.DELETED,
                technician, before, null);

        req.setLastUpdated(LocalDateTime.now());
        requestRepo.save(req);

        pushEmployeeDetails(req);
    }


    public List<PricingRequestCardDto> getMyPricingRequests(
            Employee employee
    ) {
        return requestRepo
                .findByAssignedPricingEmployee(employee)
                .stream()
                .map(pricingRequestMapper::toPricingCardDto)
                .toList();
    }


    // عرض القطع
    public PartsDetailsDto getParts(
            Integer requestId,
            Employee employee
    ) {
        CarServiceRequest req = requestRepo.findById(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));

        if (employee != null && employee.getEmployeeRole() == EmployeeRole.PRICING) {

            if (req.getAssignedPricingEmployee() == null ||
                    !req.getAssignedPricingEmployee().getId().equals(employee.getId())) {

                throw new ApiException("غير مصرح لك");
            }
        }

        // الفني: فقط على الطلبات المسندة له
        if (employee != null && employee.getEmployeeRole() == EmployeeRole.TECHNICIAN) {
            validateTechnician(req, employee);
        }

        // قطع العمل فقط؛ نسخ التقارير المجمدة تُعرض من التقرير نفسه
        List<RequestPart> parts = cycleService.workingParts(requestId);

        PartsDetailsDto dto = new PartsDetailsDto();
        dto.setNotes(
                requestMapper.getRequestNotes(req)
        );
        List<PartReportDto> list = new ArrayList<>();

        int totalQuantity = 0;
        int totalLabor = 0;
        int totalPartsPrice = 0;

        for (RequestPart part : parts) {

            PartReportDto p = new PartReportDto();

            p.setPartId(part.getId());
            p.setName(part.getName());
            p.setType(part.getType());
            p.setQuantity(part.getQuantity());

            p.setFinalPrice(part.getFinalPrice());

            p.setLaborCost(part.getLaborCost());
            p.setPriced(Boolean.TRUE.equals(part.getPriced()));
            p.setNotes(part.getNotes());
            boolean paid = cycleService.isPartPaid(part);
            p.setPaid(paid);
            p.setLocked(paid || cycleService.isPartPaymentInProgress(part));

            Integer totalPrice = null;

            int quantity = part.getQuantity() == null ? 0 : part.getQuantity();
            if (part.getFinalPrice() != null) {
                totalPrice = part.getFinalPrice() * quantity;
                totalPartsPrice += totalPrice;
            }

            p.setTotalPrice(totalPrice);

            totalQuantity += quantity;
            totalLabor += LaborCostPolicy.laborTotal(part);

            list.add(p);
        }

        boolean priced = !parts.isEmpty() && parts.stream()
                .allMatch(p -> Boolean.TRUE.equals(p.getPriced()));

        dto.setPriced(priced);
        dto.setPricingStatus(req.getPricingStatus());
        dto.setParts(list);
        dto.setTotalParts(totalQuantity);
        dto.setTotalLabor(totalLabor);
        dto.setTotalPartsPrice(totalPartsPrice);
        dto.setGrandTotal(totalPartsPrice + totalLabor);
        RepairCycleService.Totals totals = cycleService.calculateTotals(req, parts);
        dto.setDiscountAmount(totals.discount());
        dto.setVatAmount(totals.vat());
        dto.setTotalWithVat(totals.grandTotal());

        return dto;
    }

    @Transactional
    public void adminAddParts(Integer requestId, AddPartsDto dto, Integer adminId) {
        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        if (dto.getParts() == null || dto.getParts().isEmpty()) {
            throw new ApiException("يجب إضافة قطعة واحدة على الأقل");
        }
        dto.getParts().forEach(this::validatePart);
        for (PartDto row : dto.getParts()) {
            RequestPart part = new RequestPart();
            part.setRequest(request);
            applyPart(part, row);
            partRepo.save(part);
            cycleService.recordPartChange(request, part.getId(), PartChangeAction.ADDED, adminId, "ADMIN",
                    null, RepairCycleService.describe(part));
        }
        if (dto.getGeneralNote() != null && !dto.getGeneralNote().isBlank()) {
            validateNote(dto.getGeneralNote().trim(), "الملاحظة العامة");
            request.setGeneralNote(dto.getGeneralNote().trim());
        }
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);
        recordAdminEdit(request, adminId, "Added " + dto.getParts().size() + " request part(s)");
        pushEmployeeDetails(request);
    }

    @Transactional
    public void adminUpdatePart(Integer requestId, Integer partId, AdminPartDto dto, Integer adminId) {
        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        RequestPart part = findWorkingPart(request, partId);
        String before = RepairCycleService.describe(part);
        validatePart(dto);
        applyPart(part, dto);
        if (dto.getFinalPrice() != null && dto.getFinalPrice() < 0) {
            throw new ApiException("سعر القطعة غير صحيح");
        }
        part.setFinalPrice(dto.getFinalPrice());
        part.setPriced(dto.getFinalPrice() != null);
        partRepo.save(part);
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);
        recordAdminEdit(request, adminId, "Edited request part " + partId);
        cycleService.recordPartChange(request, partId, PartChangeAction.UPDATED, adminId, "ADMIN",
                before, RepairCycleService.describe(part));
        pushEmployeeDetails(request);
    }

    @Transactional
    public void adminDeletePart(Integer requestId, Integer partId, Integer adminId) {
        CarServiceRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException("الطلب غير موجود"));
        RequestPart part = findWorkingPart(request, partId);
        String before = RepairCycleService.describe(part);
        partRepo.delete(part);
        request.setLastUpdated(LocalDateTime.now());
        requestRepo.save(request);
        recordAdminEdit(request, adminId, "Removed request part " + partId);
        cycleService.recordPartChange(request, partId, PartChangeAction.DELETED, adminId, "ADMIN",
                before, null);
        pushEmployeeDetails(request);
    }


    private void recordAdminEdit(CarServiceRequest request, Integer adminId, String action) {
        RequestNote note = new RequestNote();
        note.setRequest(request);
        note.setRequestStatus(request.getStaffStatus());
        note.setType(RequestNoteType.ADMIN);
        note.setCreatedAt(LocalDateTime.now());
        note.setNote("Admin " + adminId + " " + action);
        noteRepo.save(note);
    }


    // =========================
    // التحقق من أن الموظف هو الفني المسند للطلب
    // (يستخدمها PricingAssignmentService أيضاً)
    // =========================
    public void validateTechnician(
            CarServiceRequest request,
            Employee technician
    ) {

        if (technician == null ||
                technician.getEmployeeRole() != EmployeeRole.TECHNICIAN) {
            throw new ApiException("غير مصرح لك بتنفيذ العملية");
        }

        if (request.getAssignedTechnician() == null ||
                !request.getAssignedTechnician().getId()
                        .equals(technician.getId())) {
            throw new ApiException("هذا الطلب غير مسند إليك");
        }
    }


    // =========================
    // Helpers
    // =========================

    // قطعة عمل تابعة للطلب؛ نسخ التقارير (report_id != null) مجمّدة ولا تُعدّل
    private RequestPart findWorkingPart(CarServiceRequest req, Integer partId) {

        RequestPart part = partRepo.findById(partId)
                .orElseThrow(() -> new ApiException("القطعة غير موجودة"));

        if (part.getRequest() == null ||
                !req.getId().equals(part.getRequest().getId())) {
            throw new ApiException("القطعة غير موجودة");
        }

        if (part.getReport() != null) {
            throw new ApiException("هذه نسخة محفوظة في تقرير سابق ولا يمكن تعديلها");
        }

        // القطعة المدفوعة (أو قيد الدفع) محمية من التعديل والحذف داخل نفس الدورة وما بعدها
        cycleService.assertPartNotLocked(part);

        return part;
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

    // تحديث شاشة تفاصيل الطلب عند الفني لحظياً (نفس topic اللي يستخدمه updateStatus)
    private void pushEmployeeDetails(CarServiceRequest req) {

        socketService.send(
                "/topic/employee-request-details/" + req.getId(),
                requestMapper.toEmployeeDetailsDto(req)
        );
    }

    private void validatePart(PartDto p) {

        if (p.getName() == null || p.getName().isBlank()) {
            throw new ApiException("اسم القطعة مطلوب");
        }

        if (p.getQuantity() == null || p.getQuantity() <= 0) {
            throw new ApiException("الكمية غير صحيحة");
        }

        if (p.getLaborCost() == null || p.getLaborCost() <= 0) {
            throw new ApiException("الأجور يجب أن تكون أعلى من 0");
        }

        if (p.getNotes() == null) {
            throw new ApiException("ملاحظة القطعة مطلوبة");
        }

        validateNote(p.getNotes().trim(), "ملاحظة القطعة");
    }

    private void validateNote(String note, String label) {

        if (note.length() < NOTE_MIN || note.length() > NOTE_MAX) {
            throw new ApiException(
                    label + " يجب أن تكون من " + NOTE_MIN + " إلى " + NOTE_MAX + " حرف"
            );
        }
    }

    private void applyPart(RequestPart part, PartDto p) {

        part.setName(p.getName().trim());
        part.setType(p.getType());
        part.setQuantity(p.getQuantity());
        part.setLaborCost(p.getLaborCost());
        part.setNotes(p.getNotes().trim());
    }

}
