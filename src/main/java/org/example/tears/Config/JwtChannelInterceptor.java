package org.example.tears.Config;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.example.tears.Enums.UserStatus;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Model.User;
import org.example.tears.Repository.UserRepository;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtChannelInterceptor implements ChannelInterceptor {

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final WebSocketSessionRegistry sessionRegistry;
    private final WebSocketSubscriptionGuard subscriptionGuard;

    private User sessionUser(StompHeaderAccessor accessor) {
        if (accessor.getUser() instanceof UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof User user) {
            return user;
        }
        return accessor.getSessionId() == null ? null : sessionRegistry.getUser(accessor.getSessionId());
    }

    /** حالة الحساب الحالية من قاعدة البيانات (مستخدم الجلسة محفوظ وقت الاتصال وقد يكون قديمًا). */
    private boolean isDisabledNow(User user) {
        if (user == null || user.getId() == null) {
            return false;
        }
        return userRepository.findById(user.getId())
                .map(current -> current.getStatus() == UserStatus.INACTIVE)
                .orElse(false);
    }

    @Override
    public Message<?> preSend(
            Message<?> message,
            MessageChannel channel
    ) {

        StompHeaderAccessor accessor =
                StompHeaderAccessor.wrap(message);

        // الاشتراك: لا يستمع مستخدم إلا لقنواته المسموحة (إشعاراته وطلباته)؛ غير المسموح يُتجاهل بصمت
        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            User subscriber = sessionUser(accessor);
            String destination = accessor.getDestination();
            if (isDisabledNow(subscriber)) {
                return null;
            }
            if (!subscriptionGuard.canSubscribe(subscriber, destination)) {
                return null;
            }
            return message;
        }

        // الإرسال (الدردشة): الحساب الذي عُطّل بعد الاتصال لا يرسل
        if (StompCommand.SEND.equals(accessor.getCommand())) {
            if (isDisabledNow(sessionUser(accessor))) {
                return null;
            }
            return message;
        }

        if (!StompCommand.CONNECT.equals(
                accessor.getCommand()
        )) {
            return message;
        }

        String auth =
                accessor.getFirstNativeHeader(
                        "Authorization"
                );

        if (auth == null ||
                !auth.startsWith("Bearer ")) {

            throw new IllegalArgumentException(
                    "ACCESS_TOKEN_INVALID"
            );
        }

        String token = auth.substring(7);

        try {

            String tokenType =
                    jwtUtil.getTokenType(token);

            if (!"ACCESS".equals(tokenType)) {

                throw new IllegalArgumentException(
                        "ACCESS_TOKEN_INVALID"
                );
            }

            String phone =
                    jwtUtil.getPhoneFromToken(token);

            String role =
                    jwtUtil.getRoleFromToken(token);

            if (phone == null ||
                    role == null) {

                throw new IllegalArgumentException(
                        "ACCESS_TOKEN_INVALID"
                );
            }

            User user =
                    userRepository
                            .findByPhoneNumber(phone)
                            .orElseThrow(() ->
                                    new IllegalArgumentException(
                                            "ACCESS_TOKEN_INVALID"
                                    )
                            );

            if (user.getStatus() == UserStatus.INACTIVE) {
                throw new IllegalArgumentException(
                        JwtAuthenticationFilter.ACCOUNT_DISABLED
                );
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            user,
                            null,
                            List.of(
                                    new SimpleGrantedAuthority(
                                            "ROLE_" + JwtAuthenticationFilter.effectiveRole(user, role)
                                    )
                            )
                    );

            accessor.setUser(authentication);
            String sessionId = accessor.getSessionId();

            if (sessionId != null) {
                sessionRegistry.register(sessionId, user);
            }


            return message;

        } catch (ExpiredJwtException e) {

            throw new IllegalArgumentException(
                    "ACCESS_TOKEN_EXPIRED"
            );

        } catch (JwtException |
                 IllegalArgumentException e) {

            throw new IllegalArgumentException(
                    "ACCESS_TOKEN_INVALID"
            );
        }
    }
}