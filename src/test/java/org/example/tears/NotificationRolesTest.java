package org.example.tears;

import org.example.tears.Enums.*;
import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.Notification;
import org.example.tears.Model.User;
import org.example.tears.Repository.CarServiceRequestRepository;
import org.example.tears.Repository.NotificationRepository;
import org.example.tears.Repository.UserDeviceRepository;
import org.example.tears.Repository.UserRepository;
import org.example.tears.Service.FcmService;
import org.example.tears.Service.NotificationService;
import org.example.tears.Service.RealtimeEventService;
import org.example.tears.Service.SocketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** الإشعارات لكل الأدوار: عربي وإنجليزي ببيانات الطلب، مستلم صحيح، عدم التكرار، واحترام إعداد الإشعارات. */
class NotificationRolesTest {

    private NotificationRepository repo;
    private SocketService sockets;
    private NotificationService service;
    private final Set<String> savedKeys = new HashSet<>();

    @BeforeEach
    void setUp() {
        repo = mock(NotificationRepository.class);
        sockets = mock(SocketService.class);
        service = new NotificationService(repo, sockets, mock(FcmService.class), mock(UserRepository.class),
                mock(UserDeviceRepository.class), mock(CarServiceRequestRepository.class),
                mock(RealtimeEventService.class));
        when(repo.save(any(Notification.class))).thenAnswer(i -> {
            Notification n = i.getArgument(0);
            n.setId(savedKeys.size() + 1);
            if (n.getDedupKey() != null) {
                savedKeys.add(n.getUser().getId() + "|" + n.getDedupKey());
            }
            return n;
        });
        when(repo.existsByUserIdAndDedupKey(anyInt(), anyString()))
                .thenAnswer(i -> savedKeys.contains(i.getArgument(0) + "|" + i.getArgument(1)));
    }

    @Test
    void everyRoleReceivesBilingualRequestNotificationsWithOrderData() {
        CarServiceRequest request = new CarServiceRequest();
        request.setId(40);
        request.setOrderNumber("TRS-1040");
        String ref = NotificationService.orderRef(request);

        for (User user : List.of(user(1, UserRole.CUSTOMER), user(2, UserRole.EMPLOYEE), user(3, UserRole.ADMIN))) {
            service.sendForRequest(user, NotificationType.REQUEST_STATUS_CHANGED, NotificationCategory.REQUEST, request,
                    "تحديث الطلب", "تم تحديث طلبك رقم " + ref,
                    "Request update", "Your request " + ref + " was updated", "STATUS:40:" + user.getId());
        }

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repo, times(3)).save(saved.capture());
        for (Notification n : saved.getAllValues()) {
            assertEquals("تم تحديث طلبك رقم TRS-1040", n.getBody());
            assertEquals("Your request TRS-1040 was updated", n.getBodyEn());
            assertEquals(NotificationEntityType.REQUEST, n.getEntityType());
            assertEquals("40", n.getEntityId());
            assertEquals(NotificationSection.REQUESTS, n.getSection());
            assertFalse(n.isReadStatus());
            verify(sockets).send(eq("/topic/notifications/" + n.getUser().getId()), any());
        }
    }

    @Test
    void sameEventIsNotifiedOnceEvenFromCallbackAndWebhook() {
        User customer = user(1, UserRole.CUSTOMER);
        for (int i = 0; i < 3; i++) {
            service.send(customer, NotificationType.PAYMENT_SUCCEEDED, NotificationCategory.PAYMENT,
                    "تم الدفع", "تم استلام دفعتك", "Payment received", "Your payment was received",
                    NotificationActionType.OPEN_ENTITY, NotificationEntityType.REQUEST, "40",
                    NotificationSection.REQUESTS, "PAYMENT_SUCCESS:INTENT:9");
        }
        verify(repo, times(1)).save(any());
        verify(sockets, times(1)).send(anyString(), any());
    }

    @Test
    void disabledNotificationsAreKeptInTheListButNotPushed() {
        User customer = user(1, UserRole.CUSTOMER);
        customer.setNotificationsEnabled(false);
        service.send(customer, NotificationType.PAYMENT_SUCCEEDED, NotificationCategory.PAYMENT,
                "تم الدفع", "تم استلام دفعتك", "Payment received", "Your payment was received",
                NotificationActionType.OPEN_ENTITY, NotificationEntityType.REQUEST, "40",
                NotificationSection.REQUESTS, "K1");
        verify(repo).save(any());
        verifyNoInteractions(sockets);
    }

    @Test
    void missingEnglishTextFallsBackToAnEnglishDefaultNotArabic() {
        User employee = user(2, UserRole.EMPLOYEE);
        service.send(employee, NotificationType.REQUEST_STATUS_CHANGED, NotificationCategory.REQUEST,
                "تحديث", "نص عربي", null, null, NotificationActionType.OPEN_ENTITY,
                NotificationEntityType.REQUEST, "40", NotificationSection.REQUESTS, "K2");
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(saved.capture());
        assertNotNull(saved.getValue().getTitleEn());
        assertFalse(saved.getValue().getTitleEn().matches(".*[\u0600-\u06FF].*"));
    }

    private static User user(int id, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setFullName("User " + id);
        u.setNotificationsEnabled(true);
        return u;
    }
}
