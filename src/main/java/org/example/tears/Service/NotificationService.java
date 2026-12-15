package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Model.*;
import org.example.tears.Repository.NotificationRepository;
import org.example.tears.Enums.NotificationActionType;
import org.example.tears.Enums.NotificationCategory;
import org.example.tears.Enums.NotificationEntityType;
import org.example.tears.Enums.NotificationSection;
import org.example.tears.Enums.NotificationTemplate;
import org.example.tears.Enums.NotificationType;
import org.example.tears.Repository.UserDeviceRepository;
import org.example.tears.Enums.UserRole;
import org.example.tears.Enums.UserStatus;
import org.example.tears.Repository.UserRepository;
import org.example.tears.DTO.RequestNotificationSummaryDto;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import lombok.extern.slf4j.Slf4j;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repo;
    private final SocketService socketService;
    private final FcmService fcmService;
    private final UserRepository userRepository;
    private final UserDeviceRepository userDeviceRepository;
    private final CarServiceRequestRepository carServiceRequestRepository;
    private final RealtimeEventService realtimeEvents;

    /** نافذة منع تكرار نفس الإشعار (بدون مفتاح حدث) لنفس المستخدم ونفس الكيان. */
    static final Duration DUPLICATE_WINDOW = Duration.ofMinutes(2);

    /**
     * النص الإنجليزي للإشعارات القديمة التي تُرسل بنص عربي حر (إشعارات الموظفين والإدارة غالبًا).
     * عام حسب النوع، والكيان المرتبط يُفتح من action كما كان.
     */
    static String[] englishFallback(NotificationType type) {
        if (type == null) {
            return new String[]{"Notification", "You have a new notification."};
        }
        return switch (type) {
            case REQUEST_CREATED -> new String[]{"New request", "A new request has been created."};
            case REQUEST_CANCELLED -> new String[]{"Request cancelled", "The request has been cancelled."};
            case REQUEST_STATUS_CHANGED -> new String[]{"Request updated", "The request status has been updated."};
            case REQUEST_ASSIGNED -> new String[]{"Request assigned", "A request has been assigned to you."};
            case REQUEST_DELIVERED -> new String[]{"Car delivered", "The car has been delivered."};
            case QUOTATION_CREATED, QUOTATION_SENT, QUOTATION_UPDATED ->
                    new String[]{"Report updated", "The pricing report has been updated."};
            case PAYMENT_REQUIRED -> new String[]{"Payment required", "A payment is required to continue."};
            case PAYMENT_SUCCEEDED -> new String[]{"Payment received", "The payment was completed successfully."};
            case PAYMENT_FAILED -> new String[]{"Payment failed", "The payment was not completed."};
            case APPOINTMENT_CONFIRMED -> new String[]{"Appointment booked", "An appointment has been booked."};
            case APPOINTMENT_RESCHEDULED -> new String[]{"Appointment rescheduled", "The appointment has been changed."};
            case APPOINTMENT_CANCELLED -> new String[]{"Appointment cancelled", "The appointment has been cancelled."};
            case REPORT_ATTACHED -> new String[]{"Report attached", "A report has been attached."};
            case CAR_RESEIVE_ATTACHED -> new String[]{"Car received", "The car has been received."};
            case SERVICE_STARTED -> new String[]{"Work started", "Work on the request has started."};
            case SERVICE_COMPLETED -> new String[]{"Work completed", "Work on the request is complete."};
            case CHAT_MESSAGE_RECEIVED -> new String[]{"New message", "You have a new message."};
            case COUPON_AVAILABLE, COUPON_EXPIRING, COUPON_APPLIED ->
                    new String[]{"Coupon update", "There is an update on your coupons."};
            case CAR_ADDED -> new String[]{"Car added", "Your car has been added."};
            case ACCOUNT_UPDATED -> new String[]{"Account updated", "Your account changes have been saved."};
            case REFUND_COMPLETED -> new String[]{"Refund completed", "Your refund has been completed."};
            case SUPPORT_TICKET_CREATED -> new String[]{"New ticket", "A new support ticket has been created."};
            case SUPPORT_TICKET_ACCEPTED -> new String[]{"Ticket update", "Your ticket is being handled."};
            case SUPPORT_TICKET_SOLVED -> new String[]{"Ticket solved", "The ticket has been resolved."};
            case WARRANTY_CREATED -> new String[]{"New warranty request", "A new warranty request has been created."};
            case WARRANTY_RECEIVING_CONFIRMED, WARRANTY_STATUS_UPDATED, WARRANTY_APPROVED,
                 WARRANTY_RECEIVED, WARRANTY_REJECTED ->
                    new String[]{"Warranty update", "The warranty request has been updated."};
            case SYSTEM_ANNOUNCEMENT -> new String[]{"Announcement", "There is a new announcement."};
        };
    }

    public void send(
            User user,
            NotificationType type,
            NotificationCategory category,
            String title,
            String body,
            NotificationActionType actionType,
            NotificationEntityType entityType,
            String entityId,
            NotificationSection section
    ) {

        String[] english = englishFallback(type);
        deliver(user, type, category, title, body, english[0], english[1],
                actionType, entityType, entityId, section, null, null);
    }

    /**
     * إشعار بنص عربي وإنجليزي كامل (مع البيانات الديناميكية) ومفتاح حدث يمنع التكرار.
     * يُستخدم لإشعارات الموظفين والإدارة والضمان والدعم خارج قوالب Figma للعميل.
     */
    public void send(
            User user,
            NotificationType type,
            NotificationCategory category,
            String titleAr,
            String bodyAr,
            String titleEn,
            String bodyEn,
            NotificationActionType actionType,
            NotificationEntityType entityType,
            String entityId,
            NotificationSection section,
            String dedupKey
    ) {
        String[] fallback = englishFallback(type);
        deliver(user, type, category, titleAr, bodyAr,
                titleEn == null ? fallback[0] : titleEn,
                bodyEn == null ? fallback[1] : bodyEn,
                actionType, entityType, entityId, section, dedupKey, null);
    }

    /** إشعار بالعربي والإنجليزي لطلب (يفتح الطلب عند الضغط). */
    public void sendForRequest(User user, NotificationType type, NotificationCategory category,
                               CarServiceRequest request, String titleAr, String bodyAr,
                               String titleEn, String bodyEn, String dedupKey) {
        if (user == null || request == null) {
            return;
        }
        send(user, type, category, titleAr, bodyAr, titleEn, bodyEn,
                NotificationActionType.OPEN_ENTITY, NotificationEntityType.REQUEST,
                request.getId() == null ? null : request.getId().toString(),
                NotificationSection.REQUESTS, dedupKey);
    }

    /** رقم الطلب المعروض في نصوص الإشعارات. */
    public static String orderRef(CarServiceRequest request) {
        if (request == null) {
            return "";
        }
        if (request.getOrderNumber() != null) {
            return request.getOrderNumber();
        }
        return request.getId() == null ? "" : String.valueOf(request.getId());
    }

    /**
     * إرسال إشعار من قوالب Figma بالعربية والإنجليزية مع بيانات ديناميكية.
     * dedupKey (اختياري): مفتاح الحدث؛ إن سبق حفظه لنفس المستخدم لا يُرسل مرة ثانية.
     */
    public void sendTemplate(
            User user,
            NotificationTemplate template,
            Map<String, String> params,
            NotificationEntityType entityType,
            String entityId,
            String dedupKey
    ) {
        if (user == null || template == null) {
            return;
        }
        Map<String, String> values = new HashMap<>();
        if (params != null) {
            params.forEach((key, value) -> {
                if (value != null) {
                    values.put(key, value);
                }
            });
        }
        values.putIfAbsent("firstName", firstName(user));

        deliver(user, template.getType(), template.getCategory(),
                NotificationTemplate.render(template.getTitleAr(), values, true),
                NotificationTemplate.render(template.getBodyAr(), values, true),
                NotificationTemplate.render(template.getTitleEn(), values, false),
                NotificationTemplate.render(template.getBodyEn(), values, false),
                entityType == null ? NotificationActionType.OPEN_SECTION : NotificationActionType.OPEN_ENTITY,
                entityType, entityId, template.getSection(),
                dedupKey, template.name());
    }

    /** بيانات الطلب الشائعة في القوالب: الاسم الأول ورقم الطلب واسم الخدمة. */
    public static Map<String, String> requestParams(CarServiceRequest request) {
        Map<String, String> params = new HashMap<>();
        if (request == null) {
            return params;
        }
        params.put("orderId", request.getOrderNumber() != null
                ? request.getOrderNumber()
                : request.getId() == null ? null : String.valueOf(request.getId()));
        if (request.getServiceOption() != null) {
            params.put("serviceName", request.getServiceOption().getDisplayName());
        }
        if (request.getCustomer() != null && request.getCustomer().getUser() != null) {
            params.put("firstName", firstName(request.getCustomer().getUser()));
        }
        return params;
    }

    /** إشعار للعميل صاحب الطلب من قالب. */
    public void notifyRequestCustomer(CarServiceRequest request, NotificationTemplate template,
                                      Map<String, String> extra, String dedupKey) {
        if (request == null || request.getCustomer() == null || request.getCustomer().getUser() == null) {
            return;
        }
        Map<String, String> params = requestParams(request);
        if (extra != null) {
            params.putAll(extra);
        }
        sendTemplate(request.getCustomer().getUser(), template, params, NotificationEntityType.REQUEST,
                request.getId() == null ? null : request.getId().toString(), dedupKey);
    }

    static String firstName(User user) {
        if (user == null) {
            return null;
        }
        String name = user.getFullNameAr() != null && !user.getFullNameAr().isBlank()
                ? user.getFullNameAr() : user.getFullName();
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.trim().split("\\s+")[0];
    }

    public static String money(Double amount) {
        if (amount == null) {
            return null;
        }
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private void deliver(
            User user,
            NotificationType type,
            NotificationCategory category,
            String title,
            String body,
            String titleEn,
            String bodyEn,
            NotificationActionType actionType,
            NotificationEntityType entityType,
            String entityId,
            NotificationSection section,
            String dedupKey,
            String templateKey
    ) {

        if (user == null) {
            return;
        }

        // منع التكرار: مفتاح الحدث نفسه، أو نفس النص لنفس الكيان خلال دقيقتين (callback + webhook)
        if (user.getId() != null) {
            if (dedupKey != null && repo.existsByUserIdAndDedupKey(user.getId(), dedupKey)) {
                log.info("Duplicate notification skipped: userId={}, key={}", user.getId(), dedupKey);
                return;
            }
            if (dedupKey == null && repo.existsByUserIdAndTypeAndEntityIdAndTitleAndBodyAndCreatedAtAfter(
                    user.getId(), type, entityId, title, body, LocalDateTime.now().minus(DUPLICATE_WINDOW))) {
                log.info("Duplicate notification skipped: userId={}, type={}, entityId={}",
                        user.getId(), type, entityId);
                return;
            }
        }

        Notification n = new Notification();

        n.setUser(user);

        n.setType(type);
        n.setCategory(category);
        n.setTitle(title);
        n.setBody(body);
        n.setTitleEn(titleEn);
        n.setBodyEn(bodyEn);
        n.setDedupKey(dedupKey);
        n.setTemplateKey(templateKey);

        n.setActionType(actionType);
        n.setEntityType(entityType);
        n.setEntityId(entityId);
        n.setSection(section);

        n.setReadStatus(false);
        n.setReadAt(null);
        n.setCreatedAt(LocalDateTime.now());

        // القيد الفريد (user_id, dedup_key) خط الدفاع الأخير ضد سباق نادر بين طلبين متزامنين
        Notification saved = repo.save(n);

        log.info(
                "Notification saved: userId={}, notificationId={}",
                user.getId(),
                saved.getId()
        );

// WebSocket + FCM
        if (Boolean.TRUE.equals(user.getNotificationsEnabled())) {

            socketService.send(
                    "/topic/notifications/" + user.getId(),
                    toDto(saved)
            );

            log.info(
                    "Sending FCM notification: userId={}, notificationId={}",
                    user.getId(),
                    saved.getId()
            );

            fcmService.send(user, saved);
        }
    }


    public void notifyActiveAdminsAboutNewRequest(
            CarServiceRequest request
    ) {
        realtimeEvents.requestCreated(request);
        List<User> admins = userRepository.findByRoleAndStatus(
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        String orderNumber = orderRef(request);
        String amount = money(request.getEstimatedPrice());

        for (User admin : admins) {
            send(
                    admin,
                    NotificationType.REQUEST_CREATED,
                    NotificationCategory.REQUEST,
                    "طلب جديد بانتظار الإسناد",
                    "تم إنشاء طلب جديد رقم "
                            + orderNumber
                            + " بقيمة "
                            + amount
                            + " ر.س، يرجى مراجعة تفاصيل الطلب.",
                    "New request awaiting assignment",
                    "A new request " + orderNumber + " worth SAR " + amount
                            + " was created. Please review the request details.",
                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.REQUEST,
                    request.getId().toString(),
                    NotificationSection.REQUESTS,
                    "ADMIN_NEW_REQUEST:" + request.getId()
            );
        }
    }
    public void notifyActiveAdminsAboutNewTicket(Ticket ticket) {

        if (ticket == null || ticket.getId() == null) {
            return;
        }

        List<User> admins = userRepository.findByRoleAndStatus(
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        String ticketNumber = ticket.getTicketNumber() != null
                ? ticket.getTicketNumber()
                : "TK-" + ticket.getId();

        String orderNumber = ticket.getRequest() != null
                && ticket.getRequest().getOrderNumber() != null
                ? ticket.getRequest().getOrderNumber()
                : "غير متوفر";

        String customerName = ticket.getCustomer() != null
                && ticket.getCustomer().getUser() != null
                && ticket.getCustomer().getUser().getFullName() != null
                ? ticket.getCustomer().getUser().getFullName()
                : "غير معروف";

        String problemType = ticket.getProblemType() != null
                ? ticket.getProblemType().name()
                : "غير محدد";

        String priority = ticket.getPriority() != null
                ? ticket.getPriority().name()
                : "غير محددة";

        String body = "تم إنشاء تذكرة جديدة رقم "
                + ticketNumber
                + " للطلب رقم "
                + orderNumber
                + ". العميل: "
                + customerName
                + ". نوع المشكلة: "
                + problemType
                + ". الأولوية: "
                + priority
                + ".";

        String bodyEn = "A new ticket " + ticketNumber
                + " was created for request " + (ticket.getRequest() != null
                && ticket.getRequest().getOrderNumber() != null ? orderNumber : "N/A")
                + ". Customer: " + (customerName.equals("غير معروف") ? "Unknown" : customerName)
                + ". Problem type: " + (ticket.getProblemType() != null ? problemType : "Not set")
                + ". Priority: " + (ticket.getPriority() != null ? priority : "Not set") + ".";

        for (User admin : admins) {
            send(
                    admin,
                    NotificationType.SUPPORT_TICKET_CREATED,
                    NotificationCategory.SUPPORT,
                    "تذكرة جديدة",
                    body,
                    "New ticket",
                    bodyEn,
                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.SUPPORT_TICKET,
                    ticket.getId().toString(),
                    NotificationSection.SUPPORT,
                    "ADMIN_NEW_TICKET:" + ticket.getId()
            );
        }
    }

    public void notifyActiveAdminsAboutNewWarranty(
            WarrantyRequest warranty
    ) {
        if (warranty == null || warranty.getId() == null) {
            return;
        }

        List<User> admins = userRepository.findByRoleAndStatus(
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        String warrantyId = warranty.getId().toString();

        String orderNumber = warranty.getRequest() != null
                && warranty.getRequest().getOrderNumber() != null
                ? warranty.getRequest().getOrderNumber()
                : "غير متوفر";

        String customerName = warranty.getCustomer() != null
                && warranty.getCustomer().getUser() != null
                && warranty.getCustomer().getUser().getFullName() != null
                ? warranty.getCustomer().getUser().getFullName()
                : "غير معروف";

        String body = "تم إنشاء طلب ضمان جديد رقم #"
                + warrantyId
                + " للطلب الأساسي رقم "
                + orderNumber
                + ". العميل: "
                + customerName
                + ".";

        String bodyEn = "A new warranty request #" + warrantyId
                + " was created for the original request "
                + (orderNumber.equals("غير متوفر") ? "N/A" : orderNumber)
                + ". Customer: " + (customerName.equals("غير معروف") ? "Unknown" : customerName) + ".";

        for (User admin : admins) {
            send(
                    admin,
                    NotificationType.WARRANTY_CREATED,
                    NotificationCategory.WARRANTY,
                    "طلب ضمان جديد",
                    body,
                    "New warranty request",
                    bodyEn,
                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.WARRANTY,
                    warrantyId,
                    NotificationSection.WARRANTY,
                    "ADMIN_NEW_WARRANTY:" + warrantyId
            );
        }
    }

    private NotificationDto toDto(Notification notification) {
        return toDto(notification, "ar");
    }

    /** lang = "en" يعيد العنوان والنص بالإنجليزية (مع الرجوع للعربية إن لم تتوفر)، وغيره بالعربية. */
    private NotificationDto toDto(Notification notification, String lang) {

        NotificationActionDto action = new NotificationActionDto();

        action.setType(notification.getActionType());
        action.setEntityType(notification.getEntityType());
        action.setEntityId(notification.getEntityId());
        action.setSection(notification.getSection());

        boolean english = isEnglish(lang)
                && notification.getTitleEn() != null && !notification.getTitleEn().isBlank();

        NotificationDto dto = new NotificationDto();

        dto.setId(notification.getId());
        dto.setType(notification.getType());
        dto.setCategory(notification.getCategory());
        dto.setTitle(english ? notification.getTitleEn() : notification.getTitle());
        dto.setBody(english ? notification.getBodyEn() : notification.getBody());
        dto.setTitleAr(notification.getTitle());
        dto.setBodyAr(notification.getBody());
        dto.setTitleEn(notification.getTitleEn());
        dto.setBodyEn(notification.getBodyEn());
        dto.setLanguage(english ? "en" : "ar");
        dto.setTemplateKey(notification.getTemplateKey());
        dto.setCreatedAt(notification.getCreatedAt());
        dto.setReadStatus(notification.isReadStatus());
        dto.setReadAt(notification.getReadAt());
        dto.setAction(action);

        return dto;
    }

    public static boolean isEnglish(String lang) {
        return lang != null && lang.trim().toLowerCase().startsWith("en");
    }

    /** النسخة القديمة بدون ترقيم (تعيد كل الإشعارات بالعربية). */
    public NotificationListResponse getUserNotifications(Integer userId) {
        return getAllUserNotifications(userId, "ar");
    }

    public NotificationListResponse getAllUserNotifications(Integer userId, String lang) {
        List<Notification> notifications = repo.findByUserIdOrderByCreatedAtDesc(userId);
        return new NotificationListResponse(
                notifications.stream().map(n -> toDto(n, lang)).toList(),
                repo.countByUserIdAndReadStatusFalse(userId),
                false,
                null
        );
    }

    /**
     * إشعارات المستخدم الحالي فقط، بالصفحات (page يبدأ من 0، size بين 1 و100).
     * nextCursor = رقم الصفحة التالية عند وجودها.
     */
    public NotificationListResponse getUserNotifications(Integer userId, int page, int size,
                                                         boolean unreadOnly, String lang) {
        if (page < 0) {
            throw new ApiException("رقم الصفحة غير صحيح");
        }
        if (size < 1 || size > 100) {
            throw new ApiException("حجم الصفحة يجب أن يكون بين 1 و100");
        }
        PageRequest pageable = PageRequest.of(page, size);
        Page<Notification> result = unreadOnly
                ? repo.findByUserIdAndReadStatusFalseOrderByCreatedAtDescIdDesc(userId, pageable)
                : repo.findByUserIdOrderByCreatedAtDescIdDesc(userId, pageable);
        return new NotificationListResponse(
                result.getContent().stream().map(n -> toDto(n, lang)).toList(),
                repo.countByUserIdAndReadStatusFalse(userId),
                result.hasNext(),
                result.hasNext() ? String.valueOf(page + 1) : null
        );
    }

    public long unreadCount(Integer userId) {
        return repo.countByUserIdAndReadStatusFalse(userId);
    }

    @Transactional
    public void markAsRead(Integer notificationId, Integer userId) {
        // البحث بالمعرّف + المستخدم معًا: إشعار مستخدم آخر يظهر كأنه غير موجود
        Notification notification = repo.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ApiException("الإشعار غير موجود"));
        if (!notification.isReadStatus()) {
            notification.setReadStatus(true);
            notification.setReadAt(LocalDateTime.now());
            repo.save(notification);
        }
    }

    @Transactional
    public void markAllAsRead(Integer userId) {
        repo.markAllAsRead(userId, LocalDateTime.now());
    }

    public String registerDevice(User user, RegisterDeviceDto dto) {

        UserDevice device =
                userDeviceRepository
                        .findByFcmToken(dto.getFcmToken())
                        .orElse(new UserDevice());

        device.setUser(user);
        device.setFcmToken(dto.getFcmToken());
        device.setDeviceType(dto.getDeviceType());
        device.setActive(true);
        device.setLastSeen(LocalDateTime.now());
        device.setUpdatedAt(LocalDateTime.now());

        if (device.getCreatedAt() == null) {
            device.setCreatedAt(LocalDateTime.now());
        }

        userDeviceRepository.save(device);

        return device.getFcmToken();
    }

    @Transactional
    public void unregisterDevice(User user, String fcmToken) {

        if (fcmToken == null || fcmToken.isBlank()) {
            throw new ApiException("FCM token is required");
        }

        UserDevice device =
                userDeviceRepository
                        .findByFcmTokenAndUserId(
                                fcmToken,
                                user.getId()
                        )
                        .orElseThrow(() ->
                                new ApiException("Device not found"));

        device.setActive(false);
        device.setUpdatedAt(LocalDateTime.now());

        userDeviceRepository.save(device);
    }

    public List<AdminDeviceDto> getAllDevicesForAdmin() {

        return userDeviceRepository.findAllByOrderByUpdatedAtDesc()
                .stream()
                .map(device -> new AdminDeviceDto(
                        device.getId(),
                        device.getUser().getId(),
                        device.getUser().getFullName(),
                        device.getUser().getPhoneNumber(),
                        device.getFcmToken(),
                        device.getDeviceType(),
                        device.getActive(),
                        device.getLastSeen()
                ))
                .toList();
    }
    public RequestNotificationSummaryDto getRequestSummaryForNotification(
            Integer notificationId,
            User user
    ) {
        // Only admins can access the request summary.
        if (user == null || user.getRole() != UserRole.ADMIN) {
            throw new ApiException("Access denied");
        }

        // Make sure this notification belongs to the authenticated admin.
        Notification notification = repo
                .findByIdAndUserId(notificationId, user.getId())
                .orElseThrow(() ->
                        new ApiException("Notification not found")
                );

        // This endpoint supports request notifications only.
        if (notification.getEntityType() != NotificationEntityType.REQUEST
                || notification.getEntityId() == null) {
            throw new ApiException(
                    "This notification is not linked to a request"
            );
        }

        Integer requestId;

        try {
            requestId = Integer.valueOf(notification.getEntityId());
        } catch (NumberFormatException exception) {
            throw new ApiException("Invalid request reference");
        }

        // Load the request linked to the notification.
        CarServiceRequest request = carServiceRequestRepository
                .findById(requestId)
                .orElseThrow(() ->
                        new ApiException("Request not found")
                );

        // Customer name.
        String customerName = null;

        if (request.getCustomer() != null
                && request.getCustomer().getUser() != null) {
            customerName = request.getCustomer()
                    .getUser()
                    .getFullName();
        }

        // Assigned technician name, not the current or pricing employee.
        String assignedTechnicianName = null;

        if (request.getAssignedTechnician() != null
                && request.getAssignedTechnician().getUser() != null) {
            assignedTechnicianName = request.getAssignedTechnician()
                    .getUser()
                    .getFullName();
        }

        return new RequestNotificationSummaryDto(
                request.getOrderNumber(),
                customerName,
                request.getEstimatedPrice(),
                "تطبيق العميل",
                request.getAppointmentDate(),
                request.getAppointmentTime(),
                assignedTechnicianName
        );
    }
}