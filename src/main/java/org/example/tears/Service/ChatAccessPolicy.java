package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Enums.UserRole;
import org.example.tears.Model.ChatRoom;
import org.example.tears.Model.Ticket;
import org.example.tears.Model.User;
import org.example.tears.Repository.ChatRoomRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * من يحق له الوصول لغرفة محادثة. قاعدة واحدة تستخدمها واجهات REST والدردشة اللحظية
 * وحارس اشتراكات WebSocket (لا يعتمد على SimpMessagingTemplate لتجنب الاعتماد الدائري).
 * - الأدمن: كل الغرف.
 * - غرفة مباشرة: طرفاها فقط.
 * - غرفة تذكرة: العميل صاحب التذكرة، وموظف الصيانة منشئها، وموظف خدمة العملاء المسند لها.
 */
@Component
@RequiredArgsConstructor
public class ChatAccessPolicy {

    private final ChatRoomRepository chatRoomRepository;

    public static boolean canAccess(ChatRoom room, User user) {
        if (room == null || user == null || user.getId() == null) {
            return false;
        }
        if (user.getRole() == UserRole.ADMIN) {
            return true;
        }
        return participantIds(room).contains(user.getId());
    }

    /** للاشتراكات: يحمّل الغرفة داخل معاملة قراءة (العلاقات كسولة). */
    @Transactional(readOnly = true)
    public boolean canAccess(Integer roomId, User user) {
        if (roomId == null) {
            return false;
        }
        return chatRoomRepository.findById(roomId)
                .map(room -> canAccess(room, user))
                .orElse(false);
    }

    /** مستخدمو الغرفة (معرّفات المستخدمين). */
    public static Set<Integer> participantIds(ChatRoom room) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (User user : participants(room)) {
            ids.add(user.getId());
        }
        return ids;
    }

    // بمفتاح المعرّف لا بـ hashCode الكيان (hashCode من Lombok يتكرر بلا نهاية عبر علاقة user↔customer)
    public static java.util.Collection<User> participants(ChatRoom room) {
        java.util.Map<Integer, User> users = new java.util.LinkedHashMap<>();
        if (room == null) {
            return users.values();
        }
        Ticket ticket = room.getTicket();
        if (ticket != null) {
            if (ticket.getCustomer() != null) {
                add(users, ticket.getCustomer().getUser());
            }
            if (ticket.getCreatedByEmployee() != null) {
                add(users, ticket.getCreatedByEmployee().getUser());
            }
            if (ticket.getAssignedSupportEmployee() != null) {
                add(users, ticket.getAssignedSupportEmployee().getUser());
            }
        } else {
            add(users, room.getUserOne());
            add(users, room.getUserTwo());
        }
        return users.values();
    }

    private static void add(java.util.Map<Integer, User> users, User user) {
        if (user != null && user.getId() != null) {
            users.putIfAbsent(user.getId(), user);
        }
    }
}
