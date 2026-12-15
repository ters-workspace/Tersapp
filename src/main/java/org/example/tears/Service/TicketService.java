package org.example.tears.Service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Enums.*;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@AllArgsConstructor
public class TicketService {
    private final TicketRepository ticketRepository;

    private final CarServiceRequestRepository requestRepository;
    private final NotificationService notificationService;
    private final ChatMessageRepository chatMessageRepository;

    private final UserRepository userRepo;
    private final EmployeeRepository employeeRepository;

    private final AuthService authService;
    private final ChatService chatService;
    private final SocketService socketService;
    private final ChatRoomRepository chatRoomRepository;
    private final RequestReportRepository reportRepository;
    private final RequestPartRepository partRepository;

    @Transactional
    public TicketResponseDto createTicket(
            HttpServletRequest httpRequest,
            CreateTicketDto dto
    ) {

        User user = authService.getAuthenticatedUser(httpRequest);

        // التذاكر ينشئها موظف الصيانة فقط (لا توجد تذاكر اعتراض من العميل)
        if (user == null || user.getEmployee() == null
                || user.getEmployee().getEmployeeRole() != EmployeeRole.TECHNICIAN) {
            throw new ApiException("إنشاء التذاكر خاص بموظف الصيانة", 403);
        }

        Employee employee = user.getEmployee();

        CarServiceRequest request =
                requestRepository.findById(dto.getRequestId())
                        .orElseThrow(() ->
                                new ApiException("الطلب غير موجود"));

        // التحقق أن موظف الصيانة هو المسند للطلب
        if (request.getAssignedTechnician() == null
                || !employee.getId().equals(request.getAssignedTechnician().getId())) {
            throw new ApiException("غير مصرح لك بإنشاء تذكرة لهذا الطلب", 403);
        }

        // ارتباط اختياري بالتقرير أو القطعة، بشرط أن يتبعا نفس الطلب
        RequestReport linkedReport = null;
        if (dto.getReportId() != null) {
            linkedReport = reportRepository.findById(dto.getReportId())
                    .filter(r -> r.getRequest() != null && request.getId().equals(r.getRequest().getId()))
                    .orElseThrow(() -> new ApiException("التقرير لا يتبع هذا الطلب"));
        }
        RequestPart linkedPart = null;
        if (dto.getPartId() != null) {
            linkedPart = partRepository.findById(dto.getPartId())
                    .filter(p -> p.getRequest() != null && request.getId().equals(p.getRequest().getId()))
                    .orElseThrow(() -> new ApiException("القطعة لا تتبع هذا الطلب"));
            if (linkedReport != null && linkedPart.getReport() != null
                    && !linkedReport.getId().equals(linkedPart.getReport().getId())) {
                throw new ApiException("القطعة لا تتبع التقرير المحدد");
            }
        }

        Optional<Ticket> activeTicket =
                ticketRepository
                        .findByRequest_IdAndCreatedByEmployee_IdAndStatusIn(
                                request.getId(),
                                employee.getId(),
                                List.of(
                                        TicketStatus.ACTIVE,
                                        TicketStatus.IN_PROGRESS
                                )
                        );

        if (activeTicket.isPresent()) {
            throw new ApiException("لديك تذكرة مفتوحة لهذا الطلب");
        }

        Ticket ticket = new Ticket();

        ticket.setProblemType(dto.getProblemType());
        ticket.setPriority(dto.getPriority());
        ticket.setDescription(ticketDescription(dto, request));

        ticket.setStatus(TicketStatus.ACTIVE);

        ticket.setCreatedAt(LocalDateTime.now());
        ticket.setUpdatedAt(LocalDateTime.now());

        ticket.setRequest(request);
        ticket.setCustomer(request.getCustomer());

        ticket.setCreatedByEmployee(user.getEmployee());
        ticket.setReport(linkedReport);
        ticket.setPart(linkedPart);
        // إنشاء التذكرة لا يغيّر مرحلة الطلب؛ أي تغيير يتم بالإجراء المعتمد بعد معالجتها
        ticket.setLocation(request.getLocation());
        ticket.setServiceOption(request.getServiceOption());

        // نحفظ أول مرة للحصول على الـ ID
        ticket = ticketRepository.save(ticket);

        // إنشاء رقم التذكرة
        ticket.setTicketNumber(
                String.format("TK-%06d", ticket.getId())
        );

        // حفظ رقم التذكرة
        ticket = ticketRepository.save(ticket);

        // إشعار الأدمن بالتذكرة الجديدة
        notificationService.notifyActiveAdminsAboutNewTicket(ticket);

        socketService.send(
                "/topic/employee-tickets/" +
                        ticket.getCreatedByEmployee().getUser().getId(),
                mapToResponse(ticket)
        );

        socketService.send(
                "/topic/support-tickets",
                toListDto(ticket)
        );

        long active =
                ticketRepository.countByStatus(TicketStatus.ACTIVE);

        long inProgress =
                ticketRepository.countByStatus(TicketStatus.IN_PROGRESS);

        long solved =
                ticketRepository.countByStatus(TicketStatus.SOLVED);

        TicketSupportCountDto countDto =
                new TicketSupportCountDto(
                        active,
                        inProgress,
                        solved
                );

        socketService.send(
                "/topic/support-ticket-count",
                countDto
        );

        return mapToResponse(ticket);
    }

    public ChatRoom getRoomByTicket(Integer ticketId, User user) {

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ApiException("التذكرة غير موجودة"));

        chatService.validateUserAccess(ticket, user);

        return chatRoomRepository
                .findByTicket(ticket)
                .orElseThrow(() -> new ApiException("لا توجد محادثة"));
    }

    public TicketResponseDto mapToResponse(Ticket ticket) {

        TicketResponseDto dto = new TicketResponseDto();

        dto.setId(ticket.getId());
        dto.setAdminDecision(adminDecision(ticket));

        dto.setTicketNumber(ticket.getTicketNumber());

        dto.setOrderNumber(ticket.getRequest().getOrderNumber());

        dto.setRequestId(ticket.getRequest().getId());

        dto.setProblemType(ticket.getProblemType());

        dto.setPriority(ticket.getPriority());

        dto.setStatus(ticket.getStatus());

        dto.setCreatedAt(ticket.getCreatedAt());

        dto.setReportId(ticket.getReport() == null ? null : ticket.getReport().getId());
        dto.setPartId(ticket.getPart() == null ? null : ticket.getPart().getId());

        dto.setCarModel( ticket.getRequest() .getCar() .getModel() .getNameAr() );

        dto.setPlateArabic(
                formatCarArTitle(ticket.getRequest().getCar())
        );

        dto.setPlateEnglish(
                formatCarEnTitle(ticket.getRequest().getCar())
        );

        return dto;
    }
    public List<TicketResponseDto> getMyTickets(
            HttpServletRequest httpRequest
    ) {

        User user = authService.getAuthenticatedUser(httpRequest);

        if (user.getEmployee() == null) {
            throw new ApiException("غير مصرح لك");
        }

        return ticketRepository
                .findByCreatedByEmployee_IdOrderByCreatedAtDesc(
                        user.getEmployee().getId()
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    /** تفاصيل التذكرة للإدارة والدعم ومنشئ التذكرة فقط. */
    public TicketDetailsDto getTicketDetails(Integer ticketId, User user) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ApiException("التذكرة غير موجودة"));
        if (!canSeeAllTickets(user) && !isCreator(ticket, user)) {
            throw new ApiException("غير مصرح لك بعرض هذه التذكرة", 403);
        }
        return mapToDetails(ticket);
    }

    /** الإدارة والدعم يبحثون في كل التذاكر؛ موظف آخر يرى تذاكره التي أنشأها فقط؛ غير ذلك ممنوع. */
    public List<TicketResponseDto> searchByOrderNumber(String orderNumber, User user) {
        boolean all = canSeeAllTickets(user);
        if (!all && (user == null || user.getEmployee() == null)) {
            throw new ApiException("غير مصرح لك بالبحث في التذاكر", 403);
        }
        return ticketRepository
                .findByRequest_OrderNumberContainingIgnoreCase(orderNumber)
                .stream()
                .filter(ticket -> all || isCreator(ticket, user))
                .map(this::mapToResponse)
                .toList();
    }

    private static boolean canSeeAllTickets(User user) {
        if (user == null) {
            return false;
        }
        return user.getRole() == UserRole.ADMIN
                || (user.getEmployee() != null && user.getEmployee().getEmployeeRole() == EmployeeRole.SUPPORT);
    }

    private static boolean isCreator(Ticket ticket, User user) {
        return user != null && user.getEmployee() != null && ticket.getCreatedByEmployee() != null
                && user.getEmployee().getId() != null
                && user.getEmployee().getId().equals(ticket.getCreatedByEmployee().getId());
    }

    /** للمسارات المقيّدة مسبقًا بالإدارة فقط (AdminTicketController). */
    public TicketDetailsDto getTicketDetails(Integer ticketId) {

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() ->
                        new ApiException("التذكرة غير موجودة"));

        return mapToDetails(ticket);
    }

    private TicketDetailsDto mapToDetails(Ticket ticket) {

        TicketDetailsDto dto = new TicketDetailsDto();

        dto.setId(ticket.getId());
        dto.setAdminDecision(adminDecision(ticket));

        dto.setTicketNumber(ticket.getTicketNumber());

        if (ticket.getServiceOption() != null){
            dto.setServiceOption(ticket.getServiceOption().name());
        }

        dto.setRequestId(ticket.getRequest().getId());

        dto.setOrderNumber(ticket.getRequest().getOrderNumber());

        dto.setCustomerName(
                ticket.getCustomer()
                        .getUser()
                        .getFullName()
        );

        dto.setCustomerPhone(
                ticket.getCustomer()
                        .getUser()
                        .getPhoneNumber()
        );


        dto.setProblemType(ticket.getProblemType());

        dto.setPriority(ticket.getPriority());

        dto.setStatus(ticket.getStatus());

        dto.setAcceptedByCustomerService(
                ticket.getAcceptedByCustomerService()
        );

        dto.setCarModel( ticket.getRequest() .getCar() .getModel() .getNameAr() );

        dto.setPlateArabic(
                formatCarArTitle(ticket.getRequest().getCar())
        );

        dto.setPlateEnglish(
                formatCarEnTitle(ticket.getRequest().getCar())
        );

        dto.setAcceptedAt(
                ticket.getAcceptedAt()
        );

        dto.setSolvedAt(
                ticket.getSolvedAt()
        );

        dto.setReportId(ticket.getReport() == null ? null : ticket.getReport().getId());
        dto.setPartId(ticket.getPart() == null ? null : ticket.getPart().getId());

        if (ticket.getLocation() != null) {

            dto.setAddress(ticket.getLocation().getAddress());

            dto.setCity(
                    extractCity(ticket.getLocation().getAddress())
            );
        }

        if (ticket.getAssignedSupportEmployee() != null) {

            dto.setAssignedSupportEmployeeName(
                    ticket.getAssignedSupportEmployee()
                            .getUser()
                            .getFullName()
            );

            dto.setAssignedSupportEmployeePhone(
                    ticket.getAssignedSupportEmployee()
                            .getUser()
                            .getPhoneNumber()
            );
        }

        dto.setDescription(ticket.getDescription());

        dto.setCreatedAt(ticket.getCreatedAt());

        dto.setUpdatedAt(ticket.getUpdatedAt());

        dto.setSolvedAt(ticket.getSolvedAt());

        if (ticket.getAssignedSupportEmployee() != null) {

            dto.setAssignedSupportEmployee(
                    ticket.getAssignedSupportEmployee()
                            .getUser()
                            .getFullName()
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

    private String formatCarArTitle(Car car) {

        if (car == null) {
            return null;
        }

        String model = car.getModel().getNameAr();

        String plate = car.getPlateNumberArabic();

        if (plate == null || plate.isBlank()) {
            return model;
        }

        String[] parts = plate.trim().split("\\s+");

        String letters;

        if (parts.length >= 3) {
            letters = parts[0] + " " + parts[1] + " " + parts[2];
        } else {
            letters = plate;
        }

        return model + " - " + letters;
    }


    private String formatCarEnTitle(Car car) {

        if (car == null) {
            return null;
        }

        String model = car.getModel().getName();

        String plate = car.getPlateNumberEnglish();

        if (plate == null || plate.isBlank()) {
            return model;
        }

        String letters;

        if (plate.length() >= 3) {
            letters = plate.substring(0, 3);
        } else {
            letters = plate;
        }

        return model + " - " + letters;
    }


    @Transactional
    public void updateStatus(
            Integer ticketId,
            UpdateTicketStatusDto dto,
            HttpServletRequest httpRequest
    ) {

        User user = authService.getAuthenticatedUser(httpRequest);

        if (user.getEmployee() == null) {
            throw new ApiException("غير مصرح");
        }

        Employee employee = user.getEmployee();

        if (employee.getEmployeeRole() != EmployeeRole.SUPPORT) {
            throw new ApiException("هذه العملية خاصة بخدمة العملاء");
        }

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() ->
                        new ApiException("التذكرة غير موجودة"));

        CarServiceRequest serviceRequest = ticket.getRequest();

        TicketStatus newStatus = dto.getStatus();

        // ============================
        // ACTIVE -> IN_PROGRESS
        // ============================

        if (ticket.getStatus() == TicketStatus.ACTIVE &&
                newStatus == TicketStatus.IN_PROGRESS) {

            if (ticket.getAssignedSupportEmployee() != null) {
                throw new ApiException("تم استلام التذكرة بواسطة موظف آخر");
            }

            ChatRoom room = chatService.createRoomIfNotExists(ticket);


            User admin = userRepo.findById(8)
                    .orElseThrow(() -> new ApiException("Admin غير موجود"));

            ChatMessage systemMessage = new ChatMessage();
            systemMessage.setChatRoom(room);
            systemMessage.setSender(admin);
            systemMessage.setType(MessageType.SYSTEM);
            systemMessage.setMessage("تم إنشاء المحادثة الخاصة بهذه التذكرة.");
            systemMessage.setCreatedAt(LocalDateTime.now());
            systemMessage.setReadStatus(ReadStatus.SENT);

            chatMessageRepository.save(systemMessage);
            chatService.sendSystemMessage(
                    room,
                    "تم إنشاء المحادثة"
            );

            // التذكرة
            ticket.setAssignedSupportEmployee(employee);
            ticket.setAcceptedByCustomerService(true);
            ticket.setAcceptedAt(LocalDateTime.now());
            ticket.setStatus(TicketStatus.IN_PROGRESS);
            ticket.setUpdatedAt(LocalDateTime.now());

// الطلب
            serviceRequest.setAssignedSupportEmployee(employee);
            serviceRequest.setCurrentEmployee(employee);
            serviceRequest.setLastUpdated(LocalDateTime.now());

            requestRepository.save(serviceRequest);
            ticketRepository.save(ticket);

            socketService.send(
                    "/topic/employee-tickets/" +
                            ticket.getCreatedByEmployee().getUser().getId(),
                    mapToResponse(ticket)
            );

            socketService.send(
                    "/topic/ticket-details/" +
                            ticket.getId(),
                    getTicketDetails(ticket.getId())
            );

            socketService.send(
                    "/topic/support-tickets",
                    toListDto(ticket)
            );
            long active =
                    ticketRepository.countByStatus(TicketStatus.ACTIVE);

            long inProgress =
                    ticketRepository.countByStatus(TicketStatus.IN_PROGRESS);

            long solved =
                    ticketRepository.countByStatus(TicketStatus.SOLVED);

            TicketSupportCountDto countDto =
                    new TicketSupportCountDto(
                            active,
                            inProgress,
                            solved
                    );

            socketService.send(
                    "/topic/support-ticket-count",
                    countDto
            );

// إشعار بدء المحادثة
            notificationService.send(
                    ticket.getCustomer().getUser(),
                    NotificationType.SUPPORT_TICKET_ACCEPTED,
                            NotificationCategory.SUPPORT,
                    "تم استلام طلبك",
                    "قام موظف خدمة العملاء باستلام طلب الضمان ويمكنك الآن بدء المحادثة.",
                    "Your request was received",
                    "A customer service agent received your warranty request. You can now start the chat.",
                    NotificationActionType.OPEN_SECTION,
                    NotificationEntityType.SUPPORT_TICKET,
                    ticket.getId().toString(),
                    NotificationSection.CHAT,
                    "TICKET_ACCEPTED:" + ticket.getId()
            );
            return;
        }

        // ============================
        // IN_PROGRESS -> SOLVED
        // ============================

        if (ticket.getStatus() == TicketStatus.IN_PROGRESS &&
                newStatus == TicketStatus.SOLVED) {

            if (ticket.getAssignedSupportEmployee() == null ||
                    !ticket.getAssignedSupportEmployee().getId().equals(employee.getId())) {

                throw new ApiException("ليست التذكرة الخاصة بك");
            }

            ticket.setStatus(TicketStatus.SOLVED);
            ticket.setSolvedAt(LocalDateTime.now());
            ticket.setUpdatedAt(LocalDateTime.now());

            serviceRequest.setCurrentEmployee(employee);
            serviceRequest.setLastUpdated(LocalDateTime.now());

            requestRepository.save(serviceRequest);
            ticketRepository.save(ticket);

            long active =
                    ticketRepository.countByStatus(TicketStatus.ACTIVE);

            long inProgress =
                    ticketRepository.countByStatus(TicketStatus.IN_PROGRESS);

            long solved =
                    ticketRepository.countByStatus(TicketStatus.SOLVED);

            TicketSupportCountDto countDto =
                    new TicketSupportCountDto(
                            active,
                            inProgress,
                            solved
                    );

            socketService.send(
                    "/topic/support-ticket-count",
                    countDto
            );

            socketService.send(
                    "/topic/employee-tickets/" +
                            ticket.getCreatedByEmployee().getUser().getId(),
                    mapToResponse(ticket)
            );

            socketService.send(
                    "/topic/ticket-details/" +
                            ticket.getId(),
                    getTicketDetails(ticket.getId())
            );

            socketService.send(
                    "/topic/support-tickets",
                    toListDto(ticket)
            );

            notificationService.send(
                    ticket.getCreatedByEmployee().getUser(),

                    NotificationType.CHAT_MESSAGE_RECEIVED,
                    NotificationCategory.CHAT,

                    "تم استلام التذكرة",
                    "قام موظف خدمة العملاء باستلام التذكرة ويمكنك الآن بدء المحادثة." ,
                    "Ticket received",
                    "A customer service agent received the ticket. You can now start the chat.",

                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.CHAT,
                    ticket.getId().toString(),
                    NotificationSection.CHAT,
                    "TICKET_RECEIVED:" + ticket.getId()
            );

            return;
        }

        throw new ApiException("انتقال حالة غير صحيح");
    }

    // =========================================================
    // معالجة الإدارة للتذاكر (إلى جانب الدعم). لا تغيّر مرحلة الطلب؛
    // الإجراء المعتمد (تعديل القطع، إعادة إرسال التقرير، تعديل الحالة إداريًا) يتم من مساراته.
    // =========================================================

    public List<TicketListDto> adminListTickets(TicketStatus status) {
        List<Ticket> tickets = status == null
                ? ticketRepository.findAllByOrderByCreatedAtDesc()
                : ticketRepository.findByStatusOrderByCreatedAtDesc(status);
        return tickets.stream().map(this::toListDto).toList();
    }

    @Transactional
    public TicketDetailsDto adminUpdateStatus(Integer ticketId, TicketStatus newStatus, User admin) {
        return adminUpdateStatus(ticketId, newStatus, null, null, false, admin);
    }

    /** من شاشة الإدارة: تذكرة «الرجوع إلى مرحلة سابقة» لا تُغلق إلا بقرار قبول أو رفض. */
    @Transactional
    public TicketDetailsDto adminUpdateStatus(Integer ticketId, AdminTicketStatusDto dto, User admin) {
        return adminUpdateStatus(ticketId, dto.getStatus(), dto.getAccepted(), dto.getDecisionNote(), true, admin);
    }

    private TicketDetailsDto adminUpdateStatus(Integer ticketId, TicketStatus newStatus, Boolean accepted,
                                               String decisionNote, boolean requireRollbackDecision,
                                               User admin) {
        if (admin == null || admin.getRole() != UserRole.ADMIN) {
            throw new ApiException("هذه العملية خاصة بالإدارة", 403);
        }
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ApiException("التذكرة غير موجودة"));
        TicketStatus current = ticket.getStatus();
        LocalDateTime now = LocalDateTime.now();

        if (current == TicketStatus.ACTIVE && newStatus == TicketStatus.IN_PROGRESS) {
            ticket.setStatus(TicketStatus.IN_PROGRESS);
        } else if ((current == TicketStatus.ACTIVE || current == TicketStatus.IN_PROGRESS)
                && newStatus == TicketStatus.SOLVED) {
            // التحقق من القرار قبل تغيير أي شيء في التذكرة
            applyRollbackDecision(ticket, accepted, decisionNote, requireRollbackDecision);
            ticket.setStatus(TicketStatus.SOLVED);
            ticket.setSolvedAt(now);
        } else {
            throw new ApiException("انتقال حالة غير صحيح");
        }
        ticket.setUpdatedAt(now);
        ticketRepository.save(ticket);

        socketService.send("/topic/support-tickets", toListDto(ticket));
        socketService.send("/topic/ticket-details/" + ticket.getId(), mapToDetails(ticket));
        socketService.send("/topic/support-ticket-count", new TicketSupportCountDto(
                ticketRepository.countByStatus(TicketStatus.ACTIVE),
                ticketRepository.countByStatus(TicketStatus.IN_PROGRESS),
                ticketRepository.countByStatus(TicketStatus.SOLVED)));

        Employee creator = ticket.getCreatedByEmployee();
        if (creator != null && creator.getUser() != null) {
            socketService.send("/topic/employee-tickets/" + creator.getUser().getId(), mapToResponse(ticket));
            boolean solved = newStatus == TicketStatus.SOLVED;
            notificationService.send(
                    creator.getUser(),
                    solved ? NotificationType.SUPPORT_TICKET_SOLVED : NotificationType.SUPPORT_TICKET_ACCEPTED,
                    NotificationCategory.SUPPORT,
                    solved ? decisionTitle(ticket, accepted) : "الإدارة تعالج التذكرة",
                    "التذكرة " + ticket.getTicketNumber() + " للطلب #"
                            + ticket.getRequest().getOrderNumber()
                            + (solved ? decisionBody(accepted, decisionNote) : " قيد المعالجة من الإدارة."),
                    solved ? decisionTitleEn(ticket, accepted) : "Administration is handling the ticket",
                    "Ticket " + ticket.getTicketNumber() + " for request #"
                            + ticket.getRequest().getOrderNumber()
                            + (solved ? decisionBodyEn(accepted, decisionNote) : " is being handled by the administration."),
                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.SUPPORT_TICKET,
                    ticket.getId().toString(),
                    NotificationSection.REQUESTS,
                    null
            );
        }
        return mapToDetails(ticket);
    }

    public List<TicketListDto> getSupportTickets(
            HttpServletRequest request,
            TicketStatus status
    ) {

        User user = authService.getAuthenticatedUser(request);

        if (user.getEmployee() == null ||
                user.getEmployee().getEmployeeRole() != EmployeeRole.SUPPORT) {

            throw new ApiException("غير مصرح");
        }

        List<Ticket> tickets;

        if (status == null) {

            tickets =
                    ticketRepository.findAllByOrderByCreatedAtDesc();

        } else {

            tickets =
                    ticketRepository
                            .findByStatusOrderByCreatedAtDesc(
                                    status
                            );
        }

        return tickets.stream()
                .map(this::toListDto)
                .toList();
    }

    public TicketListDto toListDto(Ticket ticket){

        TicketListDto dto = new TicketListDto();

        dto.setId(ticket.getId());

        dto.setTicketNumber(ticket.getTicketNumber());

        dto.setOrderNumber(ticket.getRequest().getOrderNumber());

        dto.setRequestId(ticket.getRequest().getId());

        dto.setCustomerName(
                ticket.getRequest()
                        .getCustomer()
                        .getUser()
                        .getFullName()
        );

        dto.setProblemType(ticket.getProblemType());

        dto.setDescription(ticket.getDescription());

        dto.setPriority(ticket.getPriority());

        dto.setStatus(ticket.getStatus());

        dto.setAcceptedByCustomerService(
                ticket.getAcceptedByCustomerService()
        );

        dto.setCreatedAt(ticket.getCreatedAt());


        if (ticket.getCreatedByEmployee() != null &&
                ticket.getCreatedByEmployee().getUser() != null) {

            dto.setCreatedByEmployeeName(
                    ticket.getCreatedByEmployee()
                            .getUser()
                            .getFullName()
            );
        }

        return dto;
    }

    public TicketSupportCountDto getSupportTicketCount(
            HttpServletRequest request
    ) {

        User user = authService.getAuthenticatedUser(request);

        if (user.getEmployee() == null ||
                user.getEmployee().getEmployeeRole() != EmployeeRole.SUPPORT) {

            throw new ApiException("غير مصرح");
        }

        long active =
                ticketRepository.countByStatus(TicketStatus.ACTIVE);

        long inProgress =
                ticketRepository.countByStatus(TicketStatus.IN_PROGRESS);

        long solved =
                ticketRepository.countByStatus(TicketStatus.SOLVED);

        return new TicketSupportCountDto(
                active,
                inProgress,
                solved
        );
    }

    public List<EmployeeSupportListDto> getSupportEmployees(
            HttpServletRequest request
    ) {

        User user = authService.getAuthenticatedUser(request);

        if (user.getEmployee() == null ||
                user.getEmployee().getEmployeeRole() != EmployeeRole.SUPPORT) {

            throw new ApiException("غير مصرح");
        }

        return employeeRepository.findAll()
                .stream()
                .map(this::toSupportEmployeeDto)
                .toList();
    }


    public List<EmployeeSupportListDto> searchSupportEmployees(
            HttpServletRequest request,
            String q
    ) {

        User user = authService.getAuthenticatedUser(request);

        if (user.getEmployee() == null ||
                user.getEmployee().getEmployeeRole() != EmployeeRole.SUPPORT) {

            throw new ApiException("غير مصرح");
        }

        String search = q == null ? "" : q.trim().toLowerCase();

        return employeeRepository.findAll()
                .stream()
                .filter(employee -> {

                    User employeeUser = employee.getUser();

                    String fullName =
                            employeeUser.getFullName() != null
                                    ? employeeUser.getFullName().toLowerCase()
                                    : "";

                    String employeeCode =
                            employee.getEmployeeCode() != null
                                    ? employee.getEmployeeCode().toLowerCase()
                                    : "";

                    String email =
                            employeeUser.getEmail() != null
                                    ? employeeUser.getEmail().toLowerCase()
                                    : "";

                    String phone =
                            employeeUser.getPhoneNumber() != null
                                    ? employeeUser.getPhoneNumber().toLowerCase()
                                    : "";

                    String city =
                            employee.getCity() != null
                                    ? employee.getCity().name().toLowerCase()
                                    : "";

                    String jobTitle =
                            employee.getJobTitle() != null
                                    ? employee.getJobTitle().name()
                                    : "";

                    return fullName.contains(search)
                            || employeeCode.contains(search)
                            || email.contains(search)
                            || phone.contains(search)
                            || city.contains(search)
                            || jobTitle.contains(search);
                })
                .map(this::toSupportEmployeeDto)
                .toList();
    }


    private EmployeeSupportListDto toSupportEmployeeDto(
            Employee employee
    ) {

        EmployeeSupportListDto dto =
                new EmployeeSupportListDto();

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

    public List<TicketListDto> searchSupportTickets(
            HttpServletRequest request,
            String q
    ) {

        User user = authService.getAuthenticatedUser(request);

        if (user.getEmployee() == null ||
                user.getEmployee().getEmployeeRole() != EmployeeRole.SUPPORT) {

            throw new ApiException("غير مصرح");
        }

        String search = q == null ? "" : q.trim().toLowerCase();

        return ticketRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .filter(ticket -> {

                    String ticketNumber =
                            ticket.getTicketNumber() != null
                                    ? ticket.getTicketNumber().toLowerCase()
                                    : "";

                    String orderNumber =
                            ticket.getRequest() != null &&
                                    ticket.getRequest().getOrderNumber() != null
                                    ? ticket.getRequest().getOrderNumber().toLowerCase()
                                    : "";

                    String customerName =
                            ticket.getCustomer() != null &&
                                    ticket.getCustomer().getUser() != null &&
                                    ticket.getCustomer().getUser().getFullName() != null
                                    ? ticket.getCustomer().getUser().getFullName().toLowerCase()
                                    : "";

                    String customerPhone =
                            ticket.getCustomer() != null &&
                                    ticket.getCustomer().getUser() != null &&
                                    ticket.getCustomer().getUser().getPhoneNumber() != null
                                    ? ticket.getCustomer().getUser().getPhoneNumber().toLowerCase()
                                    : "";

                    return ticketNumber.contains(search)
                            || orderNumber.contains(search)
                            || customerName.contains(search)
                            || customerPhone.contains(search);
                })
                .map(this::toListDto)
                .toList();
    }

    /**
     * تذكرة «الرجوع إلى مرحلة سابقة»: المرحلة المطلوبة وسبب الرجوع إلزاميان، ويجب أن تكون المرحلة
     * قبل المرحلة الحالية في مسار الطلب. يُضافان إلى الوصف دون أعمدة جديدة،
     * والإدارة تنقل الطلب يدويًا عبر تعديل الحالة الإداري ثم تغلق التذكرة.
     */
    private String ticketDescription(CreateTicketDto dto, CarServiceRequest request) {
        if (dto.getProblemType() != TicketProblemType.STAGE_ROLLBACK) {
            return dto.getDescription();
        }
        StaffRequestStatus target = dto.getTargetStage();
        String reason = dto.getRollbackReason() == null ? "" : dto.getRollbackReason().trim();
        if (target == null) {
            throw new ApiException("حدد المرحلة المطلوب الرجوع إليها");
        }
        if (reason.isEmpty()) {
            throw new ApiException("سبب الرجوع مطلوب");
        }
        StaffRequestStatus current = request.getStaffStatus();
        if (current == null || !current.passed(target)) {
            throw new ApiException("المرحلة المطلوبة يجب أن تكون قبل المرحلة الحالية للطلب");
        }
        return "طلب الرجوع إلى مرحلة «" + stageLabel(target) + "» (من «" + stageLabel(current) + "»)"
                + "\nسبب الرجوع: " + reason
                + "\n" + dto.getDescription();
    }

    private static String stageLabel(StaffRequestStatus status) {
        return switch (status) {
            case NEW -> "جديد";
            case RECEIVED -> "تم الاستلام";
            case INSPECTION_IN_PROGRESS -> "جاري الفحص";
            case PARTS_REGISTERING -> "تسجيل القطع";
            case PRICING -> "جاري التسعير";
            case REPORT_WRITING -> "إرفاق التقرير";
            case PURCHASING -> "جاري شراء القطع";
            case REPAIRING -> "جاري الإصلاح";
            case TESTING -> "قيد التجربة";
            case DELIVERY_IN_PROGRESS -> "جاهز للتسليم";
            case DELIVERED -> "تم التسليم";
        };
    }

    private static final String DECISION_PREFIX = "قرار الإدارة: ";

    private void applyRollbackDecision(Ticket ticket, Boolean accepted, String note, boolean required) {
        if (ticket.getProblemType() != TicketProblemType.STAGE_ROLLBACK) {
            if (accepted != null) {
                throw new ApiException("قرار القبول أو الرفض خاص بتذاكر الرجوع إلى مرحلة سابقة");
            }
            return;
        }
        if (accepted == null) {
            if (required) {
                throw new ApiException("حدد قرار الإدارة: قبول أو رفض طلب الرجوع");
            }
            return;
        }
        String trimmed = note == null ? "" : note.trim();
        ticket.setDescription(ticket.getDescription()
                + "\n" + DECISION_PREFIX + (accepted ? "مقبول" : "مرفوض")
                + (trimmed.isEmpty() ? "" : " - " + trimmed));
    }

    private static String decisionTitle(Ticket ticket, Boolean accepted) {
        if (ticket.getProblemType() == TicketProblemType.STAGE_ROLLBACK && accepted != null) {
            return accepted ? "تم قبول طلب الرجوع" : "تم رفض طلب الرجوع";
        }
        return "تمت معالجة التذكرة";
    }

    private static String decisionTitleEn(Ticket ticket, Boolean accepted) {
        if (ticket.getProblemType() == TicketProblemType.STAGE_ROLLBACK && accepted != null) {
            return accepted ? "Rollback request accepted" : "Rollback request rejected";
        }
        return "Ticket handled";
    }

    private static String decisionBodyEn(Boolean accepted, String note) {
        if (accepted == null) {
            return " was handled by the administration.";
        }
        String trimmed = note == null ? "" : note.trim();
        return (accepted ? " The administration accepted the rollback request."
                : " The administration rejected the rollback request.")
                + (trimmed.isEmpty() ? "" : " " + trimmed);
    }

    private static String decisionBody(Boolean accepted, String note) {
        if (accepted == null) {
            return " تمت معالجتها من الإدارة.";
        }
        String trimmed = note == null ? "" : note.trim();
        return (accepted ? " قبلت الإدارة طلب الرجوع." : " رفضت الإدارة طلب الرجوع.")
                + (trimmed.isEmpty() ? "" : " " + trimmed);
    }

    /** قرار الإدارة المسجّل في وصف التذكرة: ACCEPTED أو REJECTED أو null. */
    public static String adminDecision(Ticket ticket) {
        String description = ticket.getDescription();
        if (ticket.getProblemType() != TicketProblemType.STAGE_ROLLBACK || description == null) {
            return null;
        }
        int at = description.lastIndexOf("\n" + DECISION_PREFIX);
        if (at < 0) {
            return null;
        }
        return description.startsWith("مقبول", at + 1 + DECISION_PREFIX.length()) ? "ACCEPTED" : "REJECTED";
    }
}
