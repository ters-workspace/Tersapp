package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * أحداث لحظية بشكل موحد، منفصلة عن قنوات الإشعارات والدردشة:
 * - /topic/events/{userId}  : أحداث المستخدم (لصاحبها فقط حسب WebSocketSubscriptionGuard).
 * - /topic/admin/events     : أحداث لوحة الإدارة (للأدمن فقط).
 * الشكل: {eventId, type, entityType, entityId, occurredAt, data}
 * eventId ثابت لنفس الحدث (type:entityType:entityId:version) فيتجاهل التطبيق التكرار،
 * والخادم نفسه لا يعيد إرسال نفس eventId لنفس القناة خلال دقيقة.
 * القنوات القديمة (/topic/request/... إلخ) تبقى كما هي دون تغيير في شكلها.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RealtimeEventService {

    public static final String USER_EVENTS = "/topic/events/";
    public static final String ADMIN_EVENTS = "/topic/admin/events";

    /** أسماء الأحداث الثابتة. */
    public static final class Types {
        public static final String REQUEST_CREATED = "REQUEST_CREATED";
        public static final String REQUEST_STATUS_CHANGED = "REQUEST_STATUS_CHANGED";
        public static final String TECHNICIAN_ASSIGNED = "TECHNICIAN_ASSIGNED";
        public static final String PAYMENT_STATUS_CHANGED = "PAYMENT_STATUS_CHANGED";
        public static final String APPOINTMENT_UPDATED = "APPOINTMENT_UPDATED";

        private Types() {
        }
    }

    static final long DEDUP_WINDOW_MS = 60_000;

    private final SocketService socketService;
    private final Map<String, Long> recent = new ConcurrentHashMap<>();

    public void toUser(Integer userId, String type, String entityType, Object entityId,
                       String version, Map<String, Object> data) {
        if (userId == null) {
            return;
        }
        publish(USER_EVENTS + userId, type, entityType, entityId, version, data);
    }

    public void toAdmins(String type, String entityType, Object entityId, String version, Map<String, Object> data) {
        publish(ADMIN_EVENTS, type, entityType, entityId, version, data);
    }

    public static String eventId(String type, String entityType, Object entityId, String version) {
        return type + ":" + entityType + ":" + entityId + (version == null ? "" : ":" + version);
    }

    void publish(String destination, String type, String entityType, Object entityId,
                 String version, Map<String, Object> data) {
        String eventId = eventId(type, entityType, entityId, version);
        long now = System.currentTimeMillis();
        cleanup(now);
        boolean[] duplicate = {false};
        recent.compute(destination + "|" + eventId, (key, at) -> {
            if (at != null && now - at <= DEDUP_WINDOW_MS) {
                duplicate[0] = true;
                return at;
            }
            return now;
        });
        if (duplicate[0]) {
            return;
        }
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", eventId);
        event.put("type", type);
        event.put("entityType", entityType);
        event.put("entityId", entityId);
        event.put("occurredAt", LocalDateTime.now().toString());
        event.put("data", data == null ? Map.of() : data);
        try {
            socketService.send(destination, event);
        } catch (RuntimeException e) {
            // الحدث اللحظي لا يُفشل العملية الأساسية؛ التطبيق يعيد الجلب عبر REST
            log.warn("Realtime event not sent: {} {}", destination, eventId, e);
        }
    }

    private void cleanup(long now) {
        if (recent.size() < 500) {
            return;
        }
        for (Iterator<Map.Entry<String, Long>> it = recent.entrySet().iterator(); it.hasNext(); ) {
            if (now - it.next().getValue() > DEDUP_WINDOW_MS) {
                it.remove();
            }
        }
    }

    /** للاختبارات: هل أُرسل الحدث مؤخرًا لهذه القناة. */
    boolean wasRecentlySent(String destination, String eventId) {
        Long at = recent.get(destination + "|" + eventId);
        return at != null && System.currentTimeMillis() - at <= DEDUP_WINDOW_MS;
    }

    // ===================== أحداث جاهزة للخدمات =====================

    /** تغيّر حالة الطلب: للعميل صاحب الطلب ولوحة الإدارة. */
    public void requestStatusChanged(org.example.tears.Model.CarServiceRequest request) {
        if (request == null || request.getId() == null) {
            return;
        }
        Map<String, Object> data = requestData(request);
        String version = String.valueOf(request.getStaffStatus());
        if (request.getCustomer() != null && request.getCustomer().getUser() != null) {
            toUser(request.getCustomer().getUser().getId(), Types.REQUEST_STATUS_CHANGED, "REQUEST",
                    request.getId(), version, data);
        }
        toAdmins(Types.REQUEST_STATUS_CHANGED, "REQUEST", request.getId(), version, data);
    }

    /** إسناد فني/موظف: للعميل وللموظف المسند وللإدارة. */
    public void technicianAssigned(org.example.tears.Model.CarServiceRequest request,
                                   org.example.tears.Model.Employee employee) {
        if (request == null || request.getId() == null || employee == null) {
            return;
        }
        Map<String, Object> data = requestData(request);
        data.put("employeeId", employee.getId());
        data.put("employeeName", employee.getUser() == null ? null : employee.getUser().getFullName());
        String version = String.valueOf(employee.getId());
        if (request.getCustomer() != null && request.getCustomer().getUser() != null) {
            toUser(request.getCustomer().getUser().getId(), Types.TECHNICIAN_ASSIGNED, "REQUEST",
                    request.getId(), version, data);
        }
        if (employee.getUser() != null) {
            toUser(employee.getUser().getId(), Types.TECHNICIAN_ASSIGNED, "REQUEST", request.getId(), version, data);
        }
        toAdmins(Types.TECHNICIAN_ASSIGNED, "REQUEST", request.getId(), version, data);
    }

    /** حالة دفع (PAID / FAILED ...) لعملية دفع: للعميل وللإدارة. */
    public void paymentStatusChanged(Integer customerUserId, Integer paymentIntentId, Integer requestId,
                                     String status, Integer amountHalala) {
        if (paymentIntentId == null || status == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paymentIntentId", paymentIntentId);
        data.put("requestId", requestId);
        data.put("status", status);
        data.put("amount", amountHalala);
        toUser(customerUserId, Types.PAYMENT_STATUS_CHANGED, "PAYMENT", paymentIntentId, status, data);
        toAdmins(Types.PAYMENT_STATUS_CHANGED, "PAYMENT", paymentIntentId, status, data);
    }

    /** طلب جديد للوحة الإدارة. */
    public void requestCreated(org.example.tears.Model.CarServiceRequest request) {
        if (request == null || request.getId() == null) {
            return;
        }
        toAdmins(Types.REQUEST_CREATED, "REQUEST", request.getId(), null, requestData(request));
    }

    private static Map<String, Object> requestData(org.example.tears.Model.CarServiceRequest request) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("requestId", request.getId());
        data.put("orderNumber", request.getOrderNumber());
        data.put("staffStatus", request.getStaffStatus() == null ? null : request.getStaffStatus().name());
        data.put("customerStatus", request.getCustomerStatus() == null ? null : request.getCustomerStatus().name());
        return data;
    }
}
