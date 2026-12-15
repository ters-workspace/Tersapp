package org.example.tears;

import jakarta.servlet.http.HttpServletRequest;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.CreateTicketDto;
import org.example.tears.DTO.PricingRequestCardDto;
import org.example.tears.DTO.TicketResponseDto;
import org.example.tears.Enums.*;
import org.example.tears.Mapper.PricingRequestMapper;
import org.example.tears.Mapper.RequestMapper;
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

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * التذاكر: ينشئها موظف الصيانة المسند فقط، بالتصنيفات الجديدة والقديمة، دون تغيير مرحلة الطلب،
 * وتعالجها الإدارة. ووسم «تم رفض التقرير» لموظف التسعير.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TicketAndPricingTagTest {

    @Mock TicketRepository ticketRepository;
    @Mock CarServiceRequestRepository requestRepository;
    @Mock NotificationService notificationService;
    @Mock ChatMessageRepository chatMessageRepository;
    @Mock UserRepository userRepo;
    @Mock EmployeeRepository employeeRepository;
    @Mock AuthService authService;
    @Mock ChatService chatService;
    @Mock SocketService socketService;
    @Mock ChatRoomRepository chatRoomRepository;
    @Mock RequestReportRepository reportRepository;
    @Mock RequestPartRepository partRepository;
    @Mock HttpServletRequest http;

    @InjectMocks TicketService ticketService;

    private final AtomicInteger ids = new AtomicInteger(900);
    private CarServiceRequest request;
    private User technicianUser;
    private RequestReport report;

    @BeforeEach
    void setUp() {
        technicianUser = employeeUser(7, EmployeeRole.TECHNICIAN);

        User customerUser = new User();
        customerUser.setId(3);
        customerUser.setFullName("Customer");
        customerUser.setRole(UserRole.CUSTOMER);
        Customer customer = new Customer();
        customer.setId(3);
        customer.setUser(customerUser);

        CarModel model = new CarModel();
        model.setName("Camry");
        model.setNameAr("كامري");
        Car car = new Car();
        car.setModel(model);

        request = new CarServiceRequest();
        request.setId(12);
        request.setOrderNumber("ORD-12");
        request.setCustomer(customer);
        request.setCar(car);
        request.setAssignedTechnician(technicianUser.getEmployee());
        request.setStaffStatus(StaffRequestStatus.REPAIRING);
        request.setCustomerStatus(CustomerRequestStatus.UNDER_REPAIR);
        request.setStage(WorkflowStage.REPAIRING);

        report = new RequestReport();
        report.setId(30);
        report.setRequest(request);
        report.setSent(true);

        when(requestRepository.findById(12)).thenReturn(Optional.of(request));
        when(reportRepository.findById(30)).thenReturn(Optional.of(report));
        when(ticketRepository.findByRequest_IdAndCreatedByEmployee_IdAndStatusIn(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(i -> {
            Ticket t = i.getArgument(0);
            if (t.getId() == null) {
                t.setId(ids.incrementAndGet());
            }
            return t;
        });
    }

    // 9. العميل وموظف التسعير والدعم لا ينشئون تذاكر
    @Test
    void onlyTechniciansCanCreateTickets() {
        User customer = request.getCustomer().getUser();
        for (User user : new User[]{customer, employeeUser(8, EmployeeRole.PRICING),
                employeeUser(9, EmployeeRole.SUPPORT), null}) {
            when(authService.getAuthenticatedUser(http)).thenReturn(user);
            ApiException e = assertThrows(ApiException.class,
                    () -> ticketService.createTicket(http, dto(TicketProblemType.CUSTOMER_UNREACHABLE)));
            assertEquals(403, e.getStatus());
        }
        verify(ticketRepository, never()).save(any());
    }

    @Test
    void anotherTechnicianCannotOpenATicketOnTheRequest() {
        when(authService.getAuthenticatedUser(http)).thenReturn(employeeUser(11, EmployeeRole.TECHNICIAN));

        ApiException e = assertThrows(ApiException.class,
                () -> ticketService.createTicket(http, dto(TicketProblemType.STAGE_ROLLBACK)));
        assertEquals(403, e.getStatus());
    }

    // 10. التذكرة بتصنيف جديد وأولوية وربط بالتقرير، ومرحلة الطلب لا تتغير
    @Test
    void technicianCreatesALinkedTicketWithoutChangingTheRequestStage() {
        when(authService.getAuthenticatedUser(http)).thenReturn(technicianUser);
        CreateTicketDto dto = dto(TicketProblemType.PARTS_REPRICING);
        dto.setPriority(TicketPriority.URGENT);
        dto.setReportId(30);

        TicketResponseDto res = ticketService.createTicket(http, dto);

        assertEquals(TicketProblemType.PARTS_REPRICING, res.getProblemType());
        assertEquals(TicketPriority.URGENT, res.getPriority());
        assertEquals(TicketStatus.ACTIVE, res.getStatus());
        assertEquals(30, res.getReportId());
        assertNotNull(res.getTicketNumber());
        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        assertEquals(CustomerRequestStatus.UNDER_REPAIR, request.getCustomerStatus());
        assertEquals(WorkflowStage.REPAIRING, request.getStage());
        verify(requestRepository, never()).save(any());
        verify(notificationService).notifyActiveAdminsAboutNewTicket(any());
    }

    @Test
    void allNewAndOldCategoriesAreAccepted() {
        when(authService.getAuthenticatedUser(http)).thenReturn(technicianUser);
        for (TicketProblemType type : TicketProblemType.values()) {
            TicketResponseDto res = ticketService.createTicket(http, dto(type));
            assertEquals(type, res.getProblemType());
        }
    }

    @Test
    void reportOrPartFromAnotherRequestIsRejected() {
        when(authService.getAuthenticatedUser(http)).thenReturn(technicianUser);
        CarServiceRequest other = new CarServiceRequest();
        other.setId(99);
        RequestReport foreignReport = new RequestReport();
        foreignReport.setId(31);
        foreignReport.setRequest(other);
        RequestPart foreignPart = new RequestPart();
        foreignPart.setId(41);
        foreignPart.setRequest(other);
        when(reportRepository.findById(31)).thenReturn(Optional.of(foreignReport));
        when(partRepository.findById(41)).thenReturn(Optional.of(foreignPart));

        CreateTicketDto withReport = dto(TicketProblemType.CUSTOMER_REAPPROVAL);
        withReport.setReportId(31);
        assertThrows(ApiException.class, () -> ticketService.createTicket(http, withReport));

        CreateTicketDto withPart = dto(TicketProblemType.CUSTOMER_REAPPROVAL);
        withPart.setPartId(41);
        assertThrows(ApiException.class, () -> ticketService.createTicket(http, withPart));
        verify(ticketRepository, never()).save(any());
    }

    // الإدارة تعالج التذكرة: ACTIVE → IN_PROGRESS → SOLVED، دون تغيير مرحلة الطلب
    @Test
    void adminProcessesTicketsAndOthersCannot() {
        Ticket ticket = new Ticket();
        ticket.setId(500);
        ticket.setTicketNumber("TK-000500");
        ticket.setRequest(request);
        ticket.setCustomer(request.getCustomer());
        ticket.setCreatedByEmployee(technicianUser.getEmployee());
        ticket.setProblemType(TicketProblemType.STAGE_ROLLBACK);
        ticket.setPriority(TicketPriority.IMPORTANT);
        ticket.setStatus(TicketStatus.ACTIVE);
        ticket.setCreatedAt(LocalDateTime.now());
        when(ticketRepository.findById(500)).thenReturn(Optional.of(ticket));

        User admin = new User();
        admin.setId(1);
        admin.setRole(UserRole.ADMIN);

        ApiException e = assertThrows(ApiException.class,
                () -> ticketService.adminUpdateStatus(500, TicketStatus.SOLVED, technicianUser));
        assertEquals(403, e.getStatus());
        assertThrows(ApiException.class, () -> ticketService.adminUpdateStatus(500, TicketStatus.ACTIVE, admin));

        ticketService.adminUpdateStatus(500, TicketStatus.IN_PROGRESS, admin);
        assertEquals(TicketStatus.IN_PROGRESS, ticket.getStatus());
        ticketService.adminUpdateStatus(500, TicketStatus.SOLVED, admin);
        assertEquals(TicketStatus.SOLVED, ticket.getStatus());
        assertNotNull(ticket.getSolvedAt());
        assertThrows(ApiException.class, () -> ticketService.adminUpdateStatus(500, TicketStatus.IN_PROGRESS, admin));

        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        verify(notificationService, times(2)).send(eq(technicianUser), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any(), any());
    }

    // تذكرة الرجوع: المرحلة والسبب إلزاميان، والمرحلة قبل الحالية، ويُكتبان في الوصف
    @Test
    void stageRollbackTicketNeedsAnEarlierStageAndAReason() {
        when(authService.getAuthenticatedUser(http)).thenReturn(technicianUser);

        CreateTicketDto noStage = dto(TicketProblemType.STAGE_ROLLBACK);
        noStage.setTargetStage(null);
        assertThrows(ApiException.class, () -> ticketService.createTicket(http, noStage));

        CreateTicketDto noReason = dto(TicketProblemType.STAGE_ROLLBACK);
        noReason.setRollbackReason("   ");
        assertThrows(ApiException.class, () -> ticketService.createTicket(http, noReason));

        // الطلب في «جاري الإصلاح»: «قيد التجربة» بعدها، و«جاري الإصلاح» نفسها ليست رجوعًا
        for (StaffRequestStatus notEarlier : new StaffRequestStatus[]{
                StaffRequestStatus.TESTING, StaffRequestStatus.REPAIRING, StaffRequestStatus.DELIVERED}) {
            CreateTicketDto later = dto(TicketProblemType.STAGE_ROLLBACK);
            later.setTargetStage(notEarlier);
            assertThrows(ApiException.class, () -> ticketService.createTicket(http, later));
        }
        verify(ticketRepository, never()).save(any());

        TicketResponseDto res = ticketService.createTicket(http, dto(TicketProblemType.STAGE_ROLLBACK));
        Ticket saved = captureSavedTicket();
        assertTrue(saved.getDescription().contains("«جاري الفحص»"));
        assertTrue(saved.getDescription().contains("سبب الرجوع: تم اكتشاف مشكلة"));
        assertTrue(saved.getDescription().endsWith("وصف"));
        assertNull(res.getAdminDecision());
        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
    }

    // الإدارة تغلق تذكرة الرجوع بقرار قبول أو رفض، دون تغيير مرحلة الطلب
    @Test
    void adminMustAcceptOrRejectAStageRollbackTicket() {
        Ticket ticket = ticket(502, TicketProblemType.STAGE_ROLLBACK);
        User admin = admin();

        assertThrows(ApiException.class, () -> ticketService.adminUpdateStatus(502,
                statusDto(TicketStatus.SOLVED, null, null), admin));
        assertEquals(TicketStatus.ACTIVE, ticket.getStatus());

        var details = ticketService.adminUpdateStatus(502,
                statusDto(TicketStatus.SOLVED, false, "المشكلة يمكن حلها في المرحلة الحالية"), admin);

        assertEquals(TicketStatus.SOLVED, ticket.getStatus());
        assertEquals("REJECTED", details.getAdminDecision());
        assertTrue(ticket.getDescription().contains("قرار الإدارة: مرفوض - المشكلة يمكن حلها"));
        assertEquals(StaffRequestStatus.REPAIRING, request.getStaffStatus());
        verify(notificationService).send(eq(technicianUser), any(), any(), eq("تم رفض طلب الرجوع"),
                any(), eq("Rollback request rejected"), any(), any(), any(), any(), any(), any());

        Ticket accepted = ticket(503, TicketProblemType.STAGE_ROLLBACK);
        var acceptedDetails = ticketService.adminUpdateStatus(503,
                statusDto(TicketStatus.SOLVED, true, null), admin);
        assertEquals("ACCEPTED", acceptedDetails.getAdminDecision());
        assertTrue(accepted.getDescription().endsWith("قرار الإدارة: مقبول"));
    }

    @Test
    void acceptOrRejectIsOnlyForStageRollbackTickets() {
        Ticket other = ticket(504, TicketProblemType.OTHER);
        User admin = admin();

        assertThrows(ApiException.class, () -> ticketService.adminUpdateStatus(504,
                statusDto(TicketStatus.SOLVED, true, null), admin));

        var details = ticketService.adminUpdateStatus(504, statusDto(TicketStatus.SOLVED, null, null), admin);
        assertEquals(TicketStatus.SOLVED, other.getStatus());
        assertNull(details.getAdminDecision());
        assertEquals("وصف", other.getDescription());
    }

    // تفاصيل التذكرة والبحث: للإدارة والدعم ومنشئ التذكرة فقط
    @Test
    void ticketDetailsAndSearchAreLimitedToAdminSupportAndCreator() {
        Ticket ticket = new Ticket();
        ticket.setId(501);
        ticket.setTicketNumber("TK-000501");
        ticket.setRequest(request);
        ticket.setCustomer(request.getCustomer());
        ticket.setCreatedByEmployee(technicianUser.getEmployee());
        ticket.setProblemType(TicketProblemType.OTHER);
        ticket.setPriority(TicketPriority.NOT_URGENT);
        ticket.setStatus(TicketStatus.ACTIVE);
        when(ticketRepository.findById(501)).thenReturn(Optional.of(ticket));
        when(ticketRepository.findByRequest_OrderNumberContainingIgnoreCase("ORD"))
                .thenReturn(java.util.List.of(ticket));

        User admin = new User();
        admin.setId(1);
        admin.setRole(UserRole.ADMIN);
        User support = employeeUser(9, EmployeeRole.SUPPORT);
        User otherTech = employeeUser(11, EmployeeRole.TECHNICIAN);
        User customer = request.getCustomer().getUser();

        for (User allowed : new User[]{admin, support, technicianUser}) {
            assertDoesNotThrow(() -> ticketService.getTicketDetails(501, allowed));
            assertEquals(1, ticketService.searchByOrderNumber("ORD", allowed).size());
        }
        for (User denied : new User[]{customer, otherTech, employeeUser(8, EmployeeRole.PRICING), null}) {
            ApiException e = assertThrows(ApiException.class, () -> ticketService.getTicketDetails(501, denied));
            assertEquals(403, e.getStatus());
        }
        // موظف آخر يبحث فيرى تذاكره فقط؛ العميل وغير المسجّل ممنوعان
        assertTrue(ticketService.searchByOrderNumber("ORD", otherTech).isEmpty());
        assertEquals(403, assertThrows(ApiException.class,
                () -> ticketService.searchByOrderNumber("ORD", customer)).getStatus());
        assertEquals(403, assertThrows(ApiException.class,
                () -> ticketService.searchByOrderNumber("ORD", null)).getStatus());
    }

    // 6. وسم «تم رفض التقرير» عند موظف التسعير فقط إذا رفض العميل آخر تقرير مرسل
    @Test
    void pricingCardShowsTheRejectedTagOnlyWhenTheLatestSentReportWasRejected() {
        RequestReportRepository reportRepo = mock(RequestReportRepository.class);
        RequestApprovalRepository approvalRepo = mock(RequestApprovalRepository.class);
        PricingRequestMapper mapper = new PricingRequestMapper(mock(RequestMapper.class), reportRepo, approvalRepo);
        CarServiceRequest req = new CarServiceRequest();
        req.setId(12);
        req.setPricingStatus(PricingStatus.PRICED);
        RequestApproval approval = new RequestApproval();
        when(reportRepo.findByRequest_IdAndLatestTrue(12)).thenReturn(Optional.of(report));
        when(approvalRepo.findByReport_Id(30)).thenReturn(Optional.of(approval));

        approval.setApproved(null);
        assertTags(mapper.toPricingCardDto(req), false);

        approval.setApproved(true);
        assertTags(mapper.toPricingCardDto(req), false);

        approval.setApproved(false);
        assertTags(mapper.toPricingCardDto(req), true);

        report.setSent(false);
        assertTags(mapper.toPricingCardDto(req), false);
    }

    // ===== helpers =====

    private Ticket ticket(int id, TicketProblemType type) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setTicketNumber("TK-000" + id);
        ticket.setRequest(request);
        ticket.setCustomer(request.getCustomer());
        ticket.setCreatedByEmployee(technicianUser.getEmployee());
        ticket.setProblemType(type);
        ticket.setPriority(TicketPriority.IMPORTANT);
        ticket.setStatus(TicketStatus.ACTIVE);
        ticket.setDescription("وصف");
        ticket.setCreatedAt(LocalDateTime.now());
        when(ticketRepository.findById(id)).thenReturn(Optional.of(ticket));
        return ticket;
    }

    private static User admin() {
        User admin = new User();
        admin.setId(1);
        admin.setRole(UserRole.ADMIN);
        return admin;
    }

    private static org.example.tears.DTO.AdminTicketStatusDto statusDto(TicketStatus status, Boolean accepted,
                                                                       String note) {
        org.example.tears.DTO.AdminTicketStatusDto dto = new org.example.tears.DTO.AdminTicketStatusDto();
        dto.setStatus(status);
        dto.setAccepted(accepted);
        dto.setDecisionNote(note);
        return dto;
    }

    private Ticket captureSavedTicket() {
        org.mockito.ArgumentCaptor<Ticket> captor = org.mockito.ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    private static void assertTags(PricingRequestCardDto card, boolean rejected) {
        assertEquals(rejected, card.isReportRejected());
        assertEquals(rejected, card.getTags().contains(PricingRequestMapper.REPORT_REJECTED_TAG));
    }

    private CreateTicketDto dto(TicketProblemType type) {
        CreateTicketDto dto = new CreateTicketDto();
        dto.setRequestId(12);
        dto.setProblemType(type);
        dto.setPriority(TicketPriority.NOT_URGENT);
        dto.setDescription("وصف");
        if (type == TicketProblemType.STAGE_ROLLBACK) {
            dto.setTargetStage(StaffRequestStatus.INSPECTION_IN_PROGRESS);
            dto.setRollbackReason("تم اكتشاف مشكلة تستدعي إعادة فحص السيارة");
        }
        return dto;
    }

    private static User employeeUser(int id, EmployeeRole role) {
        User user = new User();
        user.setId(id * 10);
        user.setFullName("Employee " + id);
        user.setRole(UserRole.EMPLOYEE);
        Employee employee = new Employee();
        employee.setId(id);
        employee.setEmployeeRole(role);
        employee.setUser(user);
        user.setEmployee(employee);
        return user;
    }
}
