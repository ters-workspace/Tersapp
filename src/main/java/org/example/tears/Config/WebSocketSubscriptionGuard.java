package org.example.tears.Config;

import lombok.RequiredArgsConstructor;
import org.example.tears.Enums.UserRole;
import org.example.tears.Model.User;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.WarrantyRepository;
import org.example.tears.Service.ChatAccessPolicy;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * صلاحيات الاشتراك في قنوات WebSocket (STOMP SUBSCRIBE).
 * - قنوات المستخدم (/topic/notifications/{userId} وأمثالها): لصاحبها فقط.
 * - قنوات الموظفين: EMPLOYEE أو ADMIN فقط.
 * - قنوات الطلب (/topic/request/{requestId}, /topic/report/{requestId}): العميل صاحب الطلب أو الموظفون/الأدمن.
 * - المحادثة (/topic/chat/{roomId} و /typing و /read و /delete): أطراف الغرفة والأدمن فقط.
 * - الضمان: /topic/warranty/{userId} لصاحبه، و /topic/warranty-details/{id} للعميل صاحبه أو الموظفين.
 * - الأحداث الموحدة: /topic/events/{userId} لصاحبها، و /topic/admin/events للأدمن.
 * - /topic/availability عامة للمستخدمين المسجلين، و /user/queue/** خاصة بجلسة المستخدم تلقائيًا.
 * - أي قناة غير معروفة تُرفض.
 */
@Component
@RequiredArgsConstructor
public class WebSocketSubscriptionGuard {

    /** قنوات تنتهي بمعرّف المستخدم ولا يشترك فيها إلا صاحبها. */
    static final List<String> OWNER_ONLY_TOPICS = List.of(
            "/topic/notifications/",
            "/topic/cars/",
            "/topic/current-orders/",
            "/topic/past-orders/",
            "/topic/locations/",
            "/topic/warranty/",
            "/topic/events/"
    );

    /** قنوات موظف تنتهي بمعرّف مستخدم الموظف: صاحبها أو الأدمن. */
    static final List<String> EMPLOYEE_OWNER_TOPICS = List.of(
            "/topic/employee-requests/",
            "/topic/employee-request-count/",
            "/topic/employee-tickets/",
            "/topic/pricing-requests/"
    );

    /** قنوات تشغيلية للموظفين والإدارة فقط. */
    static final List<String> STAFF_TOPICS = List.of(
            "/topic/employee-request-details/",
            "/topic/employee-warranty-details/",
            "/topic/pricing-request-details/",
            "/topic/support-tickets",
            "/topic/support-ticket-count",
            "/topic/ticket-details/"
    );

    /** قنوات الطلب: المعرّف = رقم الطلب. */
    static final List<String> REQUEST_TOPICS = List.of(
            "/topic/request/",
            "/topic/report/"
    );

    /** قنوات عامة لأي مستخدم مسجل. */
    static final List<String> PUBLIC_TOPICS = List.of(
            "/topic/availability"
    );

    static final String CHAT_PREFIX = "/topic/chat/";
    static final String WARRANTY_DETAILS_PREFIX = "/topic/warranty-details/";
    static final String ADMIN_EVENTS = "/topic/admin/events";
    static final String USER_QUEUE_PREFIX = "/user/queue/";

    private final CarServiceRequestRepository requestRepository;
    private final WarrantyRepository warrantyRepository;
    private final ChatAccessPolicy chatAccessPolicy;

    public boolean canSubscribe(User user, String destination) {
        if (destination == null) {
            return false;
        }
        if (user == null || user.getId() == null || user.getRole() == null) {
            return false;
        }

        if (PUBLIC_TOPICS.contains(destination)) {
            return true;
        }
        if (destination.startsWith(USER_QUEUE_PREFIX)) {
            // وجهات /user/** يحوّلها الوسيط لجلسة المستخدم نفسه فقط
            return true;
        }
        if (destination.equals(ADMIN_EVENTS)) {
            return user.getRole() == UserRole.ADMIN;
        }
        if (destination.startsWith(CHAT_PREFIX)) {
            return chatAccessPolicy.canAccess(chatRoomId(destination), user);
        }
        if (destination.startsWith(WARRANTY_DETAILS_PREFIX)) {
            if (isStaff(user)) {
                return true;
            }
            Integer warrantyId = trailingId(destination, WARRANTY_DETAILS_PREFIX);
            return warrantyId != null
                    && warrantyRepository.existsByIdAndCustomer_User_Id(warrantyId, user.getId());
        }
        for (String prefix : OWNER_ONLY_TOPICS) {
            if (destination.startsWith(prefix)) {
                return user.getId().equals(trailingId(destination, prefix));
            }
        }
        for (String prefix : EMPLOYEE_OWNER_TOPICS) {
            if (destination.startsWith(prefix)) {
                return user.getRole() == UserRole.ADMIN
                        || (user.getRole() == UserRole.EMPLOYEE
                        && user.getId().equals(trailingId(destination, prefix)));
            }
        }
        for (String prefix : STAFF_TOPICS) {
            if (destination.startsWith(prefix)) {
                return isStaff(user);
            }
        }
        for (String prefix : REQUEST_TOPICS) {
            if (destination.startsWith(prefix)) {
                if (isStaff(user)) {
                    return true;
                }
                Integer requestId = trailingId(destination, prefix);
                return requestId != null
                        && requestRepository.existsByIdAndCustomer_User_Id(requestId, user.getId());
            }
        }
        // قناة غير معروفة: رفض افتراضي
        return false;
    }

    private static boolean isStaff(User user) {
        return user.getRole() == UserRole.ADMIN || user.getRole() == UserRole.EMPLOYEE;
    }

    /** /topic/chat/{roomId} أو /topic/chat/{roomId}/typing|read|delete */
    static Integer chatRoomId(String destination) {
        String rest = destination.substring(CHAT_PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash >= 0) {
            String suffix = rest.substring(slash);
            if (!suffix.equals("/typing") && !suffix.equals("/read") && !suffix.equals("/delete")) {
                return null;
            }
            rest = rest.substring(0, slash);
        }
        return trailingId(rest, "");
    }

    /** المعرّف بعد البادئة؛ أي شيء غير رقم صحيح (أو مسار أعمق) = null فيُرفض الاشتراك. */
    static Integer trailingId(String destination, String prefix) {
        String rest = destination.substring(prefix.length());
        if (rest.isEmpty() || !rest.chars().allMatch(Character::isDigit) || rest.length() > 10) {
            return null;
        }
        try {
            return Integer.valueOf(rest);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
