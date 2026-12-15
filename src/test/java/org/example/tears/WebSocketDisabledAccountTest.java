package org.example.tears;

import org.example.tears.Config.JwtChannelInterceptor;
import org.example.tears.Config.WebSocketSessionRegistry;
import org.example.tears.Config.WebSocketSubscriptionGuard;
import org.example.tears.Enums.UserRole;
import org.example.tears.Enums.UserStatus;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Model.User;
import org.example.tears.Repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Regression: الحساب المعطّل لا يتصل بـ WebSocket، ولا يشترك أو يرسل بجلسة فُتحت قبل التعطيل. */
class WebSocketDisabledAccountTest {

    private static final String PHONE = "+966555555555";

    private JwtUtil jwtUtil;
    private UserRepository userRepository;
    private WebSocketSessionRegistry sessions;
    private WebSocketSubscriptionGuard guard;
    private JwtChannelInterceptor interceptor;
    private final MessageChannel channel = mock(MessageChannel.class);

    @BeforeEach
    void setUp() {
        jwtUtil = mock(JwtUtil.class);
        userRepository = mock(UserRepository.class);
        sessions = mock(WebSocketSessionRegistry.class);
        guard = mock(WebSocketSubscriptionGuard.class);
        when(guard.canSubscribe(any(), anyString())).thenReturn(true);
        interceptor = new JwtChannelInterceptor(jwtUtil, userRepository, sessions, guard);
    }

    private static User user(UserStatus status) {
        User u = new User();
        u.setId(12);
        u.setPhoneNumber(PHONE);
        u.setRole(UserRole.EMPLOYEE);
        u.setStatus(status);
        return u;
    }

    private Message<byte[]> connect() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer t");
        accessor.setSessionId("s1");
        accessor.setLeaveMutable(true);
        when(jwtUtil.getTokenType("t")).thenReturn("ACCESS");
        when(jwtUtil.getPhoneFromToken("t")).thenReturn(PHONE);
        when(jwtUtil.getRoleFromToken("t")).thenReturn("EMPLOYEE");
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Message<byte[]> frame(StompCommand command, User sessionUser) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setSessionId("s1");
        accessor.setDestination(command == StompCommand.SEND ? "/app/chat.send" : "/topic/notifications/12");
        accessor.setUser(new UsernamePasswordAuthenticationToken(sessionUser, null, List.of()));
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void disabledAccountCannotConnect() {
        Message<byte[]> message = connect();
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.of(user(UserStatus.INACTIVE)));

        assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, channel));
        verify(sessions, never()).register(anyString(), any());
    }

    @Test
    void activeAccountStillConnects() {
        Message<byte[]> message = connect();
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.of(user(UserStatus.ACTIVE)));

        assertNotNull(interceptor.preSend(message, channel));
        verify(sessions).register(eq("s1"), any());
    }

    @Test
    void sessionOpenedBeforeDeactivationCannotSubscribeOrSend() {
        User connectedAsActive = user(UserStatus.ACTIVE);
        when(userRepository.findById(12)).thenReturn(Optional.of(user(UserStatus.INACTIVE)));

        assertNull(interceptor.preSend(frame(StompCommand.SUBSCRIBE, connectedAsActive), channel));
        assertNull(interceptor.preSend(frame(StompCommand.SEND, connectedAsActive), channel));
    }

    @Test
    void activeSessionStillSubscribesAndSends() {
        User active = user(UserStatus.ACTIVE);
        when(userRepository.findById(12)).thenReturn(Optional.of(active));

        assertNotNull(interceptor.preSend(frame(StompCommand.SUBSCRIBE, active), channel));
        assertNotNull(interceptor.preSend(frame(StompCommand.SEND, active), channel));
    }
}
