package org.example.tears;

import org.example.tears.Api.ApiException;
import org.example.tears.Config.WebSocketSessionRegistry;
import org.example.tears.Config.WebSocketSubscriptionGuard;
import org.example.tears.Controller.ChatSocketController;
import org.example.tears.DTO.ChatMessageResponse;
import org.example.tears.DTO.DeleteMessageDto;
import org.example.tears.DTO.SendMessageDto;
import org.example.tears.Enums.ChatStatus;
import org.example.tears.Enums.MessageType;
import org.example.tears.Enums.NotificationCategory;
import org.example.tears.Enums.NotificationEntityType;
import org.example.tears.Enums.NotificationSection;
import org.example.tears.Enums.NotificationType;
import org.example.tears.Enums.UserRole;
import org.example.tears.Model.ChatMessage;
import org.example.tears.Model.ChatRoom;
import org.example.tears.Model.Customer;
import org.example.tears.Model.Employee;
import org.example.tears.Model.Ticket;
import org.example.tears.Model.User;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.ChatMessageRepository;
import org.example.tears.Repository.ChatRoomRepository;
import org.example.tears.Repository.EmployeeRepository;
import org.example.tears.Repository.NotificationRepository;
import org.example.tears.Repository.UserRepository;
import org.example.tears.Repository.WarrantyRepository;
import org.example.tears.Service.ChatAccessPolicy;
import org.example.tears.Service.ChatService;
import org.example.tears.Service.FileStorageService;
import org.example.tears.Service.NotificationService;
import org.example.tears.Service.PresenceService;
import org.example.tears.Service.RealtimeEventService;
import org.example.tears.Service.SocketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * الدردشة وصلاحيات WebSocket والأحداث الموحدة:
 * الإرسال والتحقق، الحفظ والسجل، التسليم للطرف الصحيح، منع اشتراك الغرباء، إشعار غير المتصل مرة لكل محادثة.
 */
class ChatAndSocketTest {

    private static final int ROOM_ID = 5;

    private ChatRoomRepository rooms;
    private ChatMessageRepository messages;
    private SimpMessagingTemplate broker;
    private UserRepository users;
    private PresenceService presence;
    private NotificationService notifications;
    private NotificationRepository notificationRepo;
    private ChatService chat;
    private WebSocketSubscriptionGuard guard;
    private WarrantyRepository warranties;

    private User customerUser;
    private User technicianUser;
    private User supportUser;
    private User outsider;
    private User admin;
    private ChatRoom room;
    private final List<ChatMessage> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        customerUser = user(1, UserRole.CUSTOMER, "0500000001", "Sara");
        technicianUser = user(2, UserRole.EMPLOYEE, "0500000002", "Tech");
        supportUser = user(3, UserRole.EMPLOYEE, "0500000003", "Support");
        outsider = user(9, UserRole.CUSTOMER, "0500000009", "Other");
        admin = user(100, UserRole.ADMIN, "0500000100", "Admin");

        Customer customer = new Customer();
        customer.setId(11);
        customer.setUser(customerUser);
        customerUser.setCustomer(customer);
        Customer otherCustomer = new Customer();
        otherCustomer.setId(19);
        otherCustomer.setUser(outsider);
        outsider.setCustomer(otherCustomer);

        Ticket ticket = new Ticket();
        ticket.setId(50);
        ticket.setCustomer(customer);
        ticket.setCreatedByEmployee(employee(21, technicianUser));
        ticket.setAssignedSupportEmployee(employee(22, supportUser));

        room = new ChatRoom();
        room.setId(ROOM_ID);
        room.setTicket(ticket);
        room.setStatus(ChatStatus.OPEN);

        rooms = mock(ChatRoomRepository.class);
        when(rooms.findById(ROOM_ID)).thenReturn(Optional.of(room));
        messages = mock(ChatMessageRepository.class);
        when(messages.save(any())).thenAnswer(i -> {
            ChatMessage m = i.getArgument(0);
            if (m.getId() == null) {
                m.setId(1000 + saved.size());
            }
            saved.add(m);
            return m;
        });
        broker = mock(SimpMessagingTemplate.class);
        users = mock(UserRepository.class);
        for (User u : List.of(customerUser, technicianUser, supportUser, outsider, admin)) {
            when(users.findByPhoneNumber(u.getPhoneNumber())).thenReturn(Optional.of(u));
        }
        presence = mock(PresenceService.class);
        notifications = mock(NotificationService.class);
        notificationRepo = mock(NotificationRepository.class);

        chat = new ChatService(rooms, messages, broker, mock(FileStorageService.class), users, presence,
                mock(EmployeeRepository.class), notifications, notificationRepo);

        ChatAccessPolicy policy = new ChatAccessPolicy(rooms);
        warranties = mock(WarrantyRepository.class);
        guard = new WebSocketSubscriptionGuard(mock(CarServiceRequestRepository.class), warranties, policy);
    }

    // ================= الإرسال والتحقق =================

    @Test
    void participantMessageIsSavedAndBroadcastToTheRoomTopicOnly() {
        chat.sendMessage(text("  مرحبا  "), customerUser.getPhoneNumber());

        assertEquals(1, saved.size());
        assertEquals("مرحبا", saved.get(0).getMessage(), "النص يُحفظ بعد إزالة المسافات");
        assertSame(customerUser, saved.get(0).getSender());
        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(broker).convertAndSend(eq("/topic/chat/" + ROOM_ID), body.capture());
        assertEquals("مرحبا", ((ChatMessageResponse) body.getValue()).getMessage());
        verifyNoMoreInteractions(broker);
    }

    @Test
    void invalidMessagesAreRejectedWithoutSavingOrBroadcasting() {
        assertEquals("لا يمكن إرسال رسالة فارغة",
                assertThrows(ApiException.class, () -> chat.sendMessage(text("   "), customerUser.getPhoneNumber()))
                        .getMessage());
        assertEquals("الرسالة طويلة جدًا (الحد 4000 حرف)",
                assertThrows(ApiException.class,
                        () -> chat.sendMessage(text("a".repeat(4001)), customerUser.getPhoneNumber())).getMessage());
        SendMessageDto system = text("رسالة نظام");
        system.setType(MessageType.SYSTEM);
        assertThrows(ApiException.class, () -> chat.sendMessage(system, customerUser.getPhoneNumber()));
        SendMessageDto image = text(null);
        image.setType(MessageType.IMAGE);
        assertThrows(ApiException.class, () -> chat.sendMessage(image, customerUser.getPhoneNumber()));

        room.setStatus(ChatStatus.CLOSED);
        assertEquals("المحادثة مغلقة",
                assertThrows(ApiException.class, () -> chat.sendMessage(text("hi"), customerUser.getPhoneNumber()))
                        .getMessage());

        assertTrue(saved.isEmpty());
        verifyNoInteractions(broker);
    }

    @Test
    void outsiderCannotSendReadOrDelete() {
        room.setStatus(ChatStatus.OPEN);
        assertThrows(ApiException.class, () -> chat.sendMessage(text("hi"), outsider.getPhoneNumber()));
        assertThrows(ApiException.class, () -> chat.getMessages(ROOM_ID, outsider));

        ChatMessage existing = message(500, customerUser, "سر");
        when(messages.findById(500)).thenReturn(Optional.of(existing));
        DeleteMessageDto delete = new DeleteMessageDto();
        delete.setMessageId(500);
        assertThrows(ApiException.class, () -> chat.deleteMessage(delete, outsider.getPhoneNumber()));
        assertFalse(Boolean.TRUE.equals(existing.getDeleted()));
        verifyNoInteractions(broker);
    }

    @Test
    void adminCanReadAnyRoom() {
        when(messages.findByChatRoomOrderByCreatedAtAsc(room)).thenReturn(List.of(message(1, customerUser, "a")));
        assertEquals(1, chat.getMessages(ROOM_ID, admin).size());
    }

    // ================= السجل والحذف =================

    @Test
    void deletedMessagesKeepTheirPlaceButHideContentAndFiles() {
        ChatMessage deleted = message(1, customerUser, "نص محذوف");
        deleted.setDeleted(true);
        deleted.setFileUrl("/uploads/chat/x.png");
        ChatMessage visible = message(2, technicianUser, "مرئي");
        when(messages.findByChatRoomOrderByCreatedAtAsc(room)).thenReturn(List.of(deleted, visible));

        List<ChatMessageResponse> history = chat.getMessages(ROOM_ID, customerUser);

        assertEquals(2, history.size());
        assertTrue(history.get(0).getDeleted());
        assertNull(history.get(0).getMessage());
        assertNull(history.get(0).getFileUrl());
        assertFalse(history.get(1).getDeleted());
        assertEquals("مرئي", history.get(1).getMessage());
        assertTrue(history.get(0).getMine());
        assertFalse(history.get(1).getMine());
    }

    @Test
    void ownerDeletesOnceAndTheRoomIsNotified() {
        ChatMessage mine = message(500, customerUser, "خطأ");
        mine.setChatRoom(room);
        when(messages.findById(500)).thenReturn(Optional.of(mine));
        DeleteMessageDto delete = new DeleteMessageDto();
        delete.setMessageId(500);

        chat.deleteMessage(delete, customerUser.getPhoneNumber());
        assertTrue(mine.getDeleted());
        verify(broker).convertAndSend(eq("/topic/chat/" + ROOM_ID + "/delete"), any(Object.class));

        assertEquals("الرسالة محذوفة مسبقًا",
                assertThrows(ApiException.class, () -> chat.deleteMessage(delete, customerUser.getPhoneNumber()))
                        .getMessage());
        // غير صاحب الرسالة (وليس أدمن) لا يحذف
        ChatMessage others = message(501, technicianUser, "x");
        others.setChatRoom(room);
        when(messages.findById(501)).thenReturn(Optional.of(others));
        DeleteMessageDto deleteOther = new DeleteMessageDto();
        deleteOther.setMessageId(501);
        assertThrows(ApiException.class, () -> chat.deleteMessage(deleteOther, customerUser.getPhoneNumber()));
    }

    @Test
    void historyPagesAreNewestFirstButChronologicalInsideThePage() {
        ChatMessage older = message(1, customerUser, "1");
        ChatMessage newer = message(2, technicianUser, "2");
        when(messages.findByChatRoomOrderByCreatedAtDesc(eq(room), any()))
                .thenReturn(new PageImpl<>(List.of(newer, older), PageRequest.of(0, 2), 5));

        Map<String, Object> page = chat.getMessagesPage(ROOM_ID, customerUser, 0, 2);

        @SuppressWarnings("unchecked")
        List<ChatMessageResponse> items = (List<ChatMessageResponse>) page.get("items");
        assertEquals(List.of("1", "2"), items.stream().map(ChatMessageResponse::getMessage).toList());
        assertEquals(true, page.get("hasMore"));
        assertEquals(5L, page.get("totalElements"));
    }

    // ================= إشعار غير المتصل =================

    @Test
    void offlineParticipantsGetOneChatNotificationPerRoomWhileUnread() {
        when(presence.isOnline(technicianUser.getPhoneNumber())).thenReturn(false);
        when(presence.isOnline(supportUser.getPhoneNumber())).thenReturn(true);

        chat.sendMessage(text("أول"), customerUser.getPhoneNumber());

        verify(notifications).send(eq(technicianUser), eq(NotificationType.CHAT_MESSAGE_RECEIVED),
                eq(NotificationCategory.CHAT), eq("رسالة جديدة"), eq("لديك رسالة جديدة من Sara."),
                eq("New message"), eq("You have a new message from Sara."), any(),
                eq(NotificationEntityType.CHAT), eq(String.valueOf(ROOM_ID)), eq(NotificationSection.CHAT), isNull());
        // المتصل لا يُشعر، والمرسل لا يُشعر نفسه
        verify(notifications, never()).send(eq(supportUser), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any());
        verify(notifications, never()).send(eq(customerUser), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any());

        // إشعاره السابق لم يُقرأ بعد: الرسالة الثانية لا تكرر الإشعار
        when(notificationRepo.existsByUserIdAndTypeAndEntityIdAndReadStatusFalse(
                technicianUser.getId(), NotificationType.CHAT_MESSAGE_RECEIVED, String.valueOf(ROOM_ID)))
                .thenReturn(true);
        chat.sendMessage(text("ثاني"), customerUser.getPhoneNumber());
        verify(notifications, times(1)).send(eq(technicianUser), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any());
    }

    @Test
    void readingTheRoomClearsItsChatNotificationSoTheNextMessageNotifiesAgain() {
        when(messages.findByChatRoomOrderByCreatedAtAsc(room)).thenReturn(List.of());
        chat.markAsRead(ROOM_ID, technicianUser);
        verify(notificationRepo).markEntityAsRead(eq(technicianUser.getId()),
                eq(NotificationType.CHAT_MESSAGE_RECEIVED), eq(String.valueOf(ROOM_ID)), any(LocalDateTime.class));
    }

    // ================= صلاحيات الاشتراك =================

    @Test
    void onlyRoomParticipantsAndAdminsCanSubscribeToChatTopics() {
        for (String suffix : List.of("", "/typing", "/read", "/delete")) {
            String topic = "/topic/chat/" + ROOM_ID + suffix;
            assertTrue(guard.canSubscribe(customerUser, topic), topic);
            assertTrue(guard.canSubscribe(technicianUser, topic), topic);
            assertTrue(guard.canSubscribe(supportUser, topic), topic);
            assertTrue(guard.canSubscribe(admin, topic), topic);
            assertFalse(guard.canSubscribe(outsider, topic), topic);
        }
        assertFalse(guard.canSubscribe(customerUser, "/topic/chat/" + ROOM_ID + "/other"));
        assertFalse(guard.canSubscribe(customerUser, "/topic/chat/999"), "غرفة غير موجودة");
        assertFalse(guard.canSubscribe(customerUser, "/topic/chat/abc"));
        assertFalse(guard.canSubscribe(null, "/topic/chat/" + ROOM_ID), "بدون مصادقة");
    }

    @Test
    void warrantyEventsAndUnknownTopicsArePermissioned() {
        assertTrue(guard.canSubscribe(customerUser, "/topic/warranty/1"));
        assertFalse(guard.canSubscribe(outsider, "/topic/warranty/1"));

        when(warranties.existsByIdAndCustomer_User_Id(70, customerUser.getId())).thenReturn(true);
        assertTrue(guard.canSubscribe(customerUser, "/topic/warranty-details/70"));
        assertFalse(guard.canSubscribe(outsider, "/topic/warranty-details/70"));
        assertTrue(guard.canSubscribe(technicianUser, "/topic/warranty-details/70"), "الموظفون");

        assertTrue(guard.canSubscribe(customerUser, "/topic/events/1"));
        assertFalse(guard.canSubscribe(outsider, "/topic/events/1"));
        assertTrue(guard.canSubscribe(admin, "/topic/admin/events"));
        assertFalse(guard.canSubscribe(technicianUser, "/topic/admin/events"));
        assertFalse(guard.canSubscribe(customerUser, "/topic/admin/events"));

        assertTrue(guard.canSubscribe(customerUser, "/topic/availability"));
        assertTrue(guard.canSubscribe(customerUser, "/user/queue/errors"));
        assertFalse(guard.canSubscribe(customerUser, "/topic/anything-new"), "قناة غير معروفة تُرفض");
        assertFalse(guard.canSubscribe(customerUser, "/queue/errors"), "قائمة مستخدم بدون /user");
    }

    @Test
    void notificationTopicIsOwnerOnlyAndSeparateFromChat() {
        assertTrue(guard.canSubscribe(customerUser, "/topic/notifications/1"));
        assertFalse(guard.canSubscribe(technicianUser, "/topic/notifications/1"));
        assertFalse(guard.canSubscribe(admin, "/topic/notifications/1"));
    }

    // ================= أخطاء الدردشة اللحظية =================

    @Test
    void socketErrorsGoToTheSenderLocalizedWithoutDetails() {
        ChatSocketController controller = new ChatSocketController(chat, mock(WebSocketSessionRegistry.class));
        StompHeaderAccessor english = StompHeaderAccessor.create(StompCommand.SEND);
        english.addNativeHeader("Accept-Language", "en");

        Map<String, Object> known = controller.handleError(new ApiException("المحادثة مغلقة"), english);
        assertEquals("ERROR", known.get("type"));
        assertEquals("CHAT_ROOM_CLOSED", known.get("messageKey"));
        assertEquals("The conversation is closed", known.get("message"));

        Map<String, Object> unexpected = controller.handleError(
                new IllegalStateException("Hibernate session closed at line 42"),
                StompHeaderAccessor.create(StompCommand.SEND));
        assertEquals("INTERNAL_ERROR", unexpected.get("messageKey"));
        assertFalse(String.valueOf(unexpected.get("message")).contains("Hibernate"));
    }

    // ================= الأحداث الموحدة =================

    @Test
    void realtimeEventsHaveAFixedShapeAndAreDeduplicated() {
        SocketService sockets = mock(SocketService.class);
        RealtimeEventService events = new RealtimeEventService(sockets);

        events.paymentStatusChanged(1, 77, 40, "PAID", 40_250);
        events.paymentStatusChanged(1, 77, 40, "PAID", 40_250);

        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(sockets, times(1)).send(eq("/topic/events/1"), body.capture());
        verify(sockets, times(1)).send(eq("/topic/admin/events"), any());
        @SuppressWarnings("unchecked")
        Map<String, Object> event = (Map<String, Object>) body.getValue();
        assertEquals(List.of("eventId", "type", "entityType", "entityId", "occurredAt", "data"),
                new ArrayList<>(event.keySet()));
        assertEquals("PAYMENT_STATUS_CHANGED:PAYMENT:77:PAID", event.get("eventId"));
        assertEquals("PAYMENT_STATUS_CHANGED", event.get("type"));

        // حالة مختلفة لنفس الدفع = حدث جديد
        events.paymentStatusChanged(1, 77, 40, "REFUNDED", 40_250);
        verify(sockets, times(2)).send(eq("/topic/events/1"), any());
    }

    // =====================================================================

    private SendMessageDto text(String value) {
        SendMessageDto dto = new SendMessageDto();
        dto.setRoomId(ROOM_ID);
        dto.setType(MessageType.TEXT);
        dto.setMessage(value);
        return dto;
    }

    private ChatMessage message(int id, User sender, String text) {
        ChatMessage m = new ChatMessage();
        m.setId(id);
        m.setSender(sender);
        m.setMessage(text);
        m.setType(MessageType.TEXT);
        m.setChatRoom(room);
        m.setCreatedAt(LocalDateTime.now());
        return m;
    }

    private static User user(int id, UserRole role, String phone, String name) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setPhoneNumber(phone);
        u.setFullName(name);
        return u;
    }

    private static Employee employee(int id, User user) {
        Employee e = new Employee();
        e.setId(id);
        e.setUser(user);
        user.setEmployee(e);
        return e;
    }
}
