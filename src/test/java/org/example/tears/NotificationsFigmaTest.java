package org.example.tears;

import org.example.tears.Api.ApiException;
import org.example.tears.Config.WebSocketSubscriptionGuard;
import org.example.tears.Enums.NotificationEntityType;
import org.example.tears.Enums.NotificationTemplate;
import org.example.tears.Enums.NotificationType;
import org.example.tears.Enums.UserRole;
import org.example.tears.Model.Notification;
import org.example.tears.Model.User;
import org.example.tears.Repository.*;
import org.example.tears.Service.FcmService;
import org.example.tears.Service.NotificationService;
import org.example.tears.Service.RealtimeEventService;
import org.example.tears.Service.SocketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** إشعارات Figma: المحتوى بالعربي والإنجليزي، المستلم الصحيح، منع التكرار، الصفحات، وصلاحيات WebSocket. */
class NotificationsFigmaTest {

    private NotificationRepository repo;
    private SocketService socketService;
    private NotificationService service;
    private CarServiceRequestRepository requestRepository;
    private WebSocketSubscriptionGuard guard;

    @BeforeEach
    void setUp() {
        repo = mock(NotificationRepository.class);
        socketService = mock(SocketService.class);
        requestRepository = mock(CarServiceRequestRepository.class);
        service = new NotificationService(repo, socketService, mock(FcmService.class),
                mock(UserRepository.class), mock(UserDeviceRepository.class), requestRepository, mock(RealtimeEventService.class));
        when(repo.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(1);
            return n;
        });
        guard = new WebSocketSubscriptionGuard(requestRepository,
                mock(org.example.tears.Repository.WarrantyRepository.class),
                mock(org.example.tears.Service.ChatAccessPolicy.class));
    }

    private static User user(int id, UserRole role, String fullName) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        user.setFullName(fullName);
        return user;
    }

    // ---------- المحتوى ----------

    @Test
    void templateRendersArabicAndEnglishWithDynamicData() {
        Map<String, String> params = Map.of("firstName", "سارة", "couponCode", "SAVE15",
                "discount", "30 ر.س", "discountEn", "SAR 30", "date", "2026-12-31");

        String bodyAr = NotificationTemplate.render(NotificationTemplate.COUPON_NEW.getBodyAr(), params, true);
        String bodyEn = NotificationTemplate.render(NotificationTemplate.COUPON_NEW.getBodyEn(), params, false);

        assertEquals("خذ كود SAVE15 ووفر 30 ر.س على طلبك الجاي قبل 2026-12-31.", bodyAr);
        assertEquals("Use code SAVE15 to save SAR 30 on your next order before 2026-12-31.", bodyEn);
    }

    @Test
    void missingFirstNameLeavesNoPlaceholderOrDanglingVocative() {
        String ar = NotificationTemplate.render(NotificationTemplate.COUPON_NEW.getTitleAr(), Map.of(), true);
        String en = NotificationTemplate.render(NotificationTemplate.COUPON_NEW.getTitleEn(), Map.of(), false);

        assertFalse(ar.contains("{"), ar);
        assertFalse(ar.contains("يا "), ar);
        assertFalse(en.contains("{"), en);
        assertFalse(en.contains(", !"), en);
    }

    @Test
    void templateIsSavedForTheRecipientInBothLanguages() {
        User customer = user(7, UserRole.CUSTOMER, "Sara Ali");
        customer.setNotificationsEnabled(true);

        service.sendTemplate(customer, NotificationTemplate.COUPON_APPLIED,
                Map.of("discount", "30 ر.س", "discountEn", "SAR 30"),
                NotificationEntityType.REQUEST, "55", "COUPON_APPLIED:INTENT:9");

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(saved.capture());
        Notification n = saved.getValue();
        assertEquals(customer, n.getUser());
        assertEquals(NotificationType.COUPON_APPLIED, n.getType());
        assertTrue(n.getBody().contains("30 ر.س"));
        assertTrue(n.getBodyEn().contains("SAR 30"));
        assertTrue(n.getBodyEn().contains("Sara"));
        assertEquals("COUPON_APPLIED:INTENT:9", n.getDedupKey());
        assertFalse(n.isReadStatus());
        verify(socketService).send(eq("/topic/notifications/7"), any());
    }

    // ---------- منع التكرار ----------

    @Test
    void sameEventKeyIsNotSavedTwice() {
        User customer = user(7, UserRole.CUSTOMER, "Sara");
        when(repo.existsByUserIdAndDedupKey(7, "PAYMENT_SUCCEEDED:INTENT:3")).thenReturn(false, true);

        for (int i = 0; i < 2; i++) {
            service.sendTemplate(customer, NotificationTemplate.PAYMENT_SUCCEEDED,
                    Map.of("orderId", "100"), NotificationEntityType.REQUEST, "100", "PAYMENT_SUCCEEDED:INTENT:3");
        }

        verify(repo, times(1)).save(any(Notification.class));
    }

    // ---------- القراءة والصفحات ----------

    @Test
    void invalidPagingIsRejectedWithClearMessage() {
        ApiException page = assertThrows(ApiException.class,
                () -> service.getUserNotifications(7, -1, 20, false, "ar"));
        assertEquals("رقم الصفحة غير صحيح", page.getMessage());
        assertThrows(ApiException.class, () -> service.getUserNotifications(7, 0, 101, false, "ar"));
    }

    @Test
    void userCannotMarkAnotherUsersNotificationAsRead() {
        when(repo.findByIdAndUserId(5, 7)).thenReturn(Optional.empty());

        ApiException e = assertThrows(ApiException.class, () -> service.markAsRead(5, 7));
        assertEquals("الإشعار غير موجود", e.getMessage());
        verify(repo, never()).save(any());
    }

    // ---------- WebSocket ----------

    @Test
    void customerSubscribesOnlyToOwnChannels() {
        User customer = user(7, UserRole.CUSTOMER, "Sara");

        assertTrue(guard.canSubscribe(customer, "/topic/notifications/7"));
        assertFalse(guard.canSubscribe(customer, "/topic/notifications/8"));
        assertFalse(guard.canSubscribe(customer, "/topic/notifications/7/x"));
        assertFalse(guard.canSubscribe(customer, "/topic/current-orders/8"));
        assertFalse(guard.canSubscribe(customer, "/topic/pricing-requests/1"));
        assertFalse(guard.canSubscribe(customer, "/topic/employee-requests/7"));
        assertFalse(guard.canSubscribe(null, "/topic/notifications/7"));
    }

    @Test
    void requestChannelOnlyForOwningCustomerOrStaff() {
        User owner = user(7, UserRole.CUSTOMER, "Sara");
        User other = user(8, UserRole.CUSTOMER, "Ali");
        when(requestRepository.existsByIdAndCustomer_User_Id(40, 7)).thenReturn(true);

        assertTrue(guard.canSubscribe(owner, "/topic/request/40"));
        assertFalse(guard.canSubscribe(other, "/topic/request/40"));
        assertTrue(guard.canSubscribe(user(2, UserRole.EMPLOYEE, "Emp"), "/topic/request/40"));
    }

    @Test
    void employeeChannelsForOwnerEmployeeOrAdmin() {
        assertTrue(guard.canSubscribe(user(3, UserRole.EMPLOYEE, "E"), "/topic/employee-requests/3"));
        assertFalse(guard.canSubscribe(user(4, UserRole.EMPLOYEE, "E"), "/topic/employee-requests/3"));
        assertTrue(guard.canSubscribe(user(1, UserRole.ADMIN, "A"), "/topic/employee-requests/3"));
        // قناة طلبات التسعير صارت لصاحبها (أو الأدمن) فقط
        assertTrue(guard.canSubscribe(user(1, UserRole.EMPLOYEE, "E"), "/topic/pricing-requests/1"));
        assertFalse(guard.canSubscribe(user(4, UserRole.EMPLOYEE, "E"), "/topic/pricing-requests/1"));
    }
}
