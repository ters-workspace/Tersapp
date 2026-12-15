package org.example.tears;

import org.example.tears.Api.ApiException;
import org.example.tears.Enums.*;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.example.tears.Service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * سلامة الفواتير: الصلاحية قبل الوجود (لا كشف لأرقام الفواتير)، رسالة تكرار واضحة،
 * حذف الملف إن لم يُحفظ سجله، وعدم الخروج من مجلد التخزين الخاص.
 */
class InvoiceIntegrityTest {

    private static final int REQUEST_ID = 12;

    @TempDir Path invoiceDir;

    private final InMemoryRepairFlowStore store = new InMemoryRepairFlowStore();
    private CarServiceRequestRepository requestRepo;
    private CarServiceRequest request;
    private Employee technician;
    private InvoiceFileStorage storage;

    @BeforeEach
    void setUp() {
        technician = new Employee();
        technician.setId(7);
        technician.setEmployeeRole(EmployeeRole.TECHNICIAN);
        User techUser = new User();
        techUser.setId(70);
        techUser.setRole(UserRole.EMPLOYEE);
        techUser.setEmployee(technician);
        technician.setUser(techUser);

        request = new CarServiceRequest();
        request.setId(REQUEST_ID);
        request.setOrderNumber("ORD-12");
        request.setAssignedTechnician(technician);
        request.setStaffStatus(StaffRequestStatus.REPAIRING);

        requestRepo = mock(CarServiceRequestRepository.class);
        when(requestRepo.findByIdForUpdate(REQUEST_ID)).thenReturn(Optional.of(request));
        storage = new InvoiceFileStorage(invoiceDir.toString());
    }

    private RepairFlowService flow(RequestInvoiceRepository invoiceRepo) {
        return new RepairFlowService(requestRepo, mock(RequestReportRepository.class),
                mock(PricingCycleRepository.class), store.purchaseRepo(), store.repairRepo(),
                store.inspectionRepo(), invoiceRepo, mock(RequestStatusHistoryRepository.class),
                mock(PartPaymentService.class), mock(RepairCycleService.class), storage,
                new InvoiceAccessPolicy(""), mock(NotificationService.class));
    }

    @Test
    void duplicateInvoiceGetsAClearConflictMessage() {
        RepairFlowService flow = flow(store.invoiceRepo());
        flow.uploadRepairInvoice(REQUEST_ID, pdf("repair"), null, technician);

        ApiException e = assertThrows(ApiException.class,
                () -> flow.uploadRepairInvoice(REQUEST_ID, pdf("repair"), null, technician));
        assertEquals(409, e.getStatus());
        assertEquals(RepairFlowService.DUPLICATE_REPAIR_INVOICE_MESSAGE, e.getMessage());
        assertEquals(1, storedFiles());
    }

    @Test
    void fileIsDeletedWhenTheDatabaseRejectsTheInvoice() {
        RequestInvoiceRepository rejecting = mock(RequestInvoiceRepository.class);
        when(rejecting.save(any(RequestInvoice.class)))
                .thenThrow(new DataIntegrityViolationException("uk_invoice_repair_hash"));

        ApiException e = assertThrows(ApiException.class,
                () -> flow(rejecting).uploadRepairInvoice(REQUEST_ID, pdf("race"), null, technician));

        assertEquals(409, e.getStatus());
        assertEquals(RepairFlowService.DUPLICATE_REPAIR_INVOICE_MESSAGE, e.getMessage());
        assertEquals(0, storedFiles());
    }

    @Test
    void fileIsDeletedOnAnyOtherSaveFailure() {
        RequestInvoiceRepository failing = mock(RequestInvoiceRepository.class);
        when(failing.save(any(RequestInvoice.class))).thenThrow(new IllegalStateException("db down"));

        assertThrows(IllegalStateException.class,
                () -> flow(failing).uploadRepairInvoice(REQUEST_ID, pdf("x"), null, technician));
        assertEquals(0, storedFiles());
    }

    @Test
    void accessIsCheckedBeforeExistence() {
        RepairFlowService flow = flow(store.invoiceRepo());
        flow.uploadRepairInvoice(REQUEST_ID, pdf("repair"), null, technician);
        Integer existingId = store.invoices.get(0).getId();
        InvoiceService invoices = new InvoiceService(store.invoiceRepo(), new InvoiceAccessPolicy(""), storage);

        Employee other = new Employee();
        other.setId(8);
        other.setEmployeeRole(EmployeeRole.PRICING);
        User otherUser = new User();
        otherUser.setRole(UserRole.EMPLOYEE);
        otherUser.setEmployee(other);

        // موظف غير مصرح: نفس الرد للفاتورة الموجودة وغير الموجودة
        ApiException existing = assertThrows(ApiException.class, () -> invoices.get(existingId, otherUser));
        ApiException missing = assertThrows(ApiException.class, () -> invoices.get(999999, otherUser));
        assertEquals(403, existing.getStatus());
        assertEquals(403, missing.getStatus());
        assertEquals(existing.getMessage(), missing.getMessage());

        // العميل وغير المسجّل: 403 قبل البحث
        User customer = new User();
        customer.setRole(UserRole.CUSTOMER);
        for (User denied : new User[]{customer, null}) {
            assertEquals(403, assertThrows(ApiException.class, () -> invoices.get(999999, denied)).getStatus());
            assertEquals(403, assertThrows(ApiException.class, () -> invoices.download(existingId, denied)).getStatus());
            assertEquals(403, assertThrows(ApiException.class,
                    () -> invoices.listForRequest(REQUEST_ID, denied)).getStatus());
        }

        // الرافع يحمّل فاتورته؛ الإدارة وحدها تحصل على 404 للفاتورة غير الموجودة
        assertArrayEquals("repair".getBytes(), invoices.download(existingId, technician.getUser()).getBody());
        User admin = new User();
        admin.setRole(UserRole.ADMIN);
        assertEquals(404, assertThrows(ApiException.class, () -> invoices.get(999999, admin)).getStatus());
    }

    @Test
    void storageKeysCannotEscapeThePrivateFolder() throws IOException {
        Path outside = invoiceDir.getParent().resolve("outside-" + System.nanoTime() + ".txt");
        Files.writeString(outside, "secret");
        try {
            String escape = "../" + outside.getFileName();
            assertThrows(ApiException.class, () -> storage.load(escape));
            assertThrows(ApiException.class, () -> storage.load("invoices/../../" + outside.getFileName()));
            storage.deleteQuietly(escape);
            assertTrue(Files.exists(outside));
        } finally {
            Files.deleteIfExists(outside);
        }

        RepairFlowService flow = flow(store.invoiceRepo());
        flow.uploadRepairInvoice(REQUEST_ID,
                new MockMultipartFile("file", "../../evil.pdf", "application/pdf", "evil".getBytes()),
                null, technician);
        String key = store.invoices.get(0).getStorageKey();
        assertTrue(key.matches("invoices/12/[0-9a-f-]{36}\\.pdf"), key);
        assertTrue(Files.exists(invoiceDir.resolve(key)));
    }

    private long storedFiles() {
        try (Stream<Path> files = Files.walk(invoiceDir)) {
            return files.filter(Files::isRegularFile).count();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static MockMultipartFile pdf(String content) {
        return new MockMultipartFile("file", content + ".pdf", "application/pdf", content.getBytes());
    }

}
