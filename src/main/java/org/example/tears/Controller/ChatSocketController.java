package org.example.tears.Controller;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.tears.Api.ApiException;
import org.example.tears.Api.ApiMessage;
import org.example.tears.Api.ApiMessageCatalog;
import org.example.tears.Config.WebSocketSessionRegistry;
import org.example.tears.DTO.DeleteMessageDto;
import org.example.tears.DTO.SendMessageDto;
import org.example.tears.DTO.TypingDto;
import org.example.tears.Model.User;
import org.example.tears.Service.ChatService;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * الدردشة اللحظية عبر STOMP: /app/chat.send و /app/chat.typing و /app/chat.delete.
 * أي خطأ يُرسل للمرسل وحده على /user/queue/errors بالشكل الموحد (بدون تفاصيل تقنية).
 */
@Slf4j
@Controller
@AllArgsConstructor
public class ChatSocketController {

    private final ChatService chatService;
    private final WebSocketSessionRegistry sessionRegistry;

    @MessageMapping("/chat.send")
    public void send(
            @Payload SendMessageDto dto,
            Principal principal,
            StompHeaderAccessor accessor
    ) {
        chatService.sendMessage(dto, currentUser(principal, accessor).getPhoneNumber());
    }

    @MessageMapping("/chat.typing")
    public void typing(
            @Payload TypingDto dto,
            Principal principal,
            StompHeaderAccessor accessor
    ) {
        chatService.sendTyping(dto, currentUser(principal, accessor).getPhoneNumber());
    }

    @MessageMapping("/chat.delete")
    public void delete(
            @Payload DeleteMessageDto dto,
            Principal principal,
            StompHeaderAccessor accessor
    ) {
        // principal.getName() لا يعيد رقم الجوال (User ليس UserDetails)، لذا نأخذ المستخدم من الجلسة
        chatService.deleteMessage(dto, currentUser(principal, accessor).getPhoneNumber());
    }

    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public Map<String, Object> handleError(Exception e, StompHeaderAccessor accessor) {
        ApiMessage message;
        if (e instanceof ApiException) {
            message = ApiMessageCatalog.resolve(e.getMessage());
        } else {
            log.warn("Chat socket error", e);
            message = ApiMessageCatalog.byKey("INTERNAL_ERROR");
        }
        boolean english = isEnglish(accessor);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "ERROR");
        body.put("success", false);
        body.put("message", message.text(english));
        body.put("messageKey", message.key());
        body.put("messageAr", message.ar());
        body.put("messageEn", message.en());
        return body;
    }

    private User currentUser(Principal principal, StompHeaderAccessor accessor) {
        if (principal instanceof Authentication authentication
                && authentication.getPrincipal() instanceof User user) {
            return user;
        }
        User user = accessor == null || accessor.getSessionId() == null
                ? null : sessionRegistry.getUser(accessor.getSessionId());
        if (user == null) {
            throw new ApiException("المستخدم غير موجود");
        }
        return user;
    }

    private static boolean isEnglish(StompHeaderAccessor accessor) {
        if (accessor == null) {
            return false;
        }
        String lang = accessor.getFirstNativeHeader("lang");
        String acceptLanguage = accessor.getFirstNativeHeader("Accept-Language");
        return org.example.tears.Api.ApiLanguage.isEnglish(lang, acceptLanguage);
    }
}
