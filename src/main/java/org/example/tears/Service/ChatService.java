package org.example.tears.Service;

import lombok.AllArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.*;
import org.example.tears.Enums.ChatStatus;
import org.example.tears.Enums.MessageType;
import org.example.tears.Enums.ReadStatus;
import org.example.tears.Enums.NotificationActionType;
import org.example.tears.Enums.NotificationCategory;
import org.example.tears.Enums.NotificationEntityType;
import org.example.tears.Enums.NotificationSection;
import org.example.tears.Enums.NotificationType;
import org.example.tears.Enums.UserRole;
import org.example.tears.Model.*;
import org.example.tears.Repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.example.tears.Enums.ReadStatus.SENT;


@Service
@AllArgsConstructor
public class ChatService {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final FileStorageService fileStorageService;

    private final UserRepository userRepo;
    private final PresenceService presenceService;
    private final EmployeeRepository employeeRepository;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;

    /** أقصى طول لرسالة نصية. */
    static final int MAX_MESSAGE_LENGTH = 4000;


    @Transactional
    public ChatRoom createRoomIfNotExists(
            Ticket ticket
    ) {

        return chatRoomRepository
                .findByTicket(ticket)
                .orElseGet(() -> {

                    ChatRoom room = new ChatRoom();

                    room.setTicket(ticket);

                    room.setCreatedAt(LocalDateTime.now());

                    room.setStatus(ChatStatus.OPEN);

                    return chatRoomRepository.save(room);
                });
    }

    public ChatRoom getRoom(Integer roomId, User user) {

        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() ->
                        new ApiException("المحادثة غير موجودة"));

        // نفس القاعدة المستخدمة في حارس اشتراكات WebSocket
        if (!ChatAccessPolicy.canAccess(room, user)) {
            throw new ApiException("غير مصرح لك بالدخول لهذه المحادثة");
        }

        return room;
    }

    public List<ChatMessageResponse> getMessages(Integer roomId, User user) {

        ChatRoom room = getRoom(roomId, user);

        return chatMessageRepository
                .findByChatRoomOrderByCreatedAtAsc(room)
                .stream()
                .map(message -> mapToResponse(message, user))
                .toList();
    }

    /**
     * سجل الرسائل مُقسّمًا لصفحات (الأحدث أولًا في الترقيم، ومرتبة تصاعديًا داخل الصفحة للعرض).
     */
    public Map<String, Object> getMessagesPage(Integer roomId, User user, int page, int size) {
        ChatRoom room = getRoom(roomId, user);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<ChatMessage> result = chatMessageRepository.findByChatRoomOrderByCreatedAtDesc(
                room, org.springframework.data.domain.PageRequest.of(Math.max(page, 0), safeSize));
        List<ChatMessageResponse> items = new java.util.ArrayList<>(result.getContent().stream()
                .map(message -> mapToResponse(message, user))
                .toList());
        java.util.Collections.reverse(items);
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("items", items);
        body.put("page", result.getNumber());
        body.put("size", result.getSize());
        body.put("totalElements", result.getTotalElements());
        body.put("hasMore", result.hasNext());
        return body;
    }

    private void validateDirectRoomAccess(
            ChatRoom room,
            User user
    ) {

        if (user.getRole() == UserRole.ADMIN) {
            return;
        }

        if (room.getUserOne() != null &&
                room.getUserOne().getId().equals(user.getId())) {
            return;
        }

        if (room.getUserTwo() != null &&
                room.getUserTwo().getId().equals(user.getId())) {
            return;
        }

        throw new ApiException("غير مصرح لك بالدخول لهذه المحادثة");
    }


    public Page<ChatMessage> getMessagesPage(
            Integer roomId,
            User user,
            Pageable pageable
    ) {

        ChatRoom room = getRoom(roomId, user);

        return chatMessageRepository
                .findByChatRoomOrderByCreatedAtDesc(
                        room,
                        pageable
                );
    }

    public void validateUserAccess(
            Ticket ticket,
            User user
    ) {

        // الأدمن
        if (user.getRole() == UserRole.ADMIN) {
            return;
        }

        // العميل (إذا مستقبلاً صار في محادثة عميل)
        if (user.getCustomer() != null &&
                ticket.getCustomer() != null &&
                ticket.getCustomer().getId().equals(user.getCustomer().getId())) {
            return;
        }

        // الموظف
        if (user.getEmployee() != null) {

            Integer employeeId = user.getEmployee().getId();

            // موظف الصيانة (منشئ التذكرة)
            if (ticket.getCreatedByEmployee() != null &&
                    ticket.getCreatedByEmployee().getId().equals(employeeId)) {
                return;
            }

            // موظف خدمة العملاء
            if (ticket.getAssignedSupportEmployee() != null &&
                    ticket.getAssignedSupportEmployee().getId().equals(employeeId)) {
                return;
            }
        }

        throw new ApiException("غير مصرح لك بالدخول لهذه المحادثة");
    }

    @Transactional
    public void sendMessage(
            SendMessageDto dto,
            String phone
    ) {

        User sender = userRepo
                .findByPhoneNumber(phone)
                .orElseThrow(() ->
                        new ApiException("المستخدم غير موجود"));

        if (dto == null || dto.getRoomId() == null) {
            throw new ApiException("رقم المحادثة مطلوب");
        }

        ChatRoom room = getRoom(
                dto.getRoomId(),
                sender
        );

        if (room.getStatus() == ChatStatus.CLOSED) {
            throw new ApiException("المحادثة مغلقة");
        }

        MessageType type = dto.getType() == null ? MessageType.TEXT : dto.getType();
        // رسائل النظام لا يرسلها المستخدم
        if (type == MessageType.SYSTEM) {
            throw new ApiException("نوع الرسالة غير صحيح");
        }
        String text = dto.getMessage() == null ? null : dto.getMessage().trim();
        if (type == MessageType.TEXT && (text == null || text.isEmpty())) {
            throw new ApiException("لا يمكن إرسال رسالة فارغة");
        }
        if (type != MessageType.TEXT && (dto.getFileUrl() == null || dto.getFileUrl().isBlank())) {
            throw new ApiException("لا يمكن إرسال رسالة فارغة");
        }
        if (text != null && text.length() > MAX_MESSAGE_LENGTH) {
            throw new ApiException("الرسالة طويلة جدًا (الحد 4000 حرف)");
        }

        ChatMessage message = new ChatMessage();

        message.setChatRoom(room);
        message.setSender(sender);
        message.setType(type);
        message.setMessage(text == null || text.isEmpty() ? null : text);
        message.setFileUrl(dto.getFileUrl());
        message.setFileName(dto.getFileName());
        message.setFileSize(dto.getFileSize());
        message.setReadStatus(ReadStatus.SENT);
        message.setVoiceDuration(dto.getVoiceDuration());
        message.setCreatedAt(LocalDateTime.now());

        chatMessageRepository.save(message);

        ChatMessageResponse response =
                mapToResponse(message, sender);

        messagingTemplate.convertAndSend(
                "/topic/chat/" + room.getId(),
                response
        );

        notifyOfflineParticipants(room, sender);
    }

    /**
     * إشعار للطرف غير المتصل: مرة واحدة لكل محادثة طالما إشعارها السابق لم يُقرأ
     * (قراءة المحادثة تُعلّم إشعارها مقروءًا فيُرسل التالي من جديد).
     */
    void notifyOfflineParticipants(ChatRoom room, User sender) {
        String roomId = room.getId() == null ? null : room.getId().toString();
        String senderName = sender.getFullName() == null ? "" : sender.getFullName();
        for (User recipient : ChatAccessPolicy.participants(room)) {
            if (recipient.getId().equals(sender.getId())) {
                continue;
            }
            if (recipient.getPhoneNumber() != null && presenceService.isOnline(recipient.getPhoneNumber())) {
                continue;
            }
            if (notificationRepository.existsByUserIdAndTypeAndEntityIdAndReadStatusFalse(
                    recipient.getId(), NotificationType.CHAT_MESSAGE_RECEIVED, roomId)) {
                continue;
            }
            notificationService.send(
                    recipient,
                    NotificationType.CHAT_MESSAGE_RECEIVED,
                    NotificationCategory.CHAT,
                    "رسالة جديدة",
                    senderName.isEmpty() ? "لديك رسالة جديدة في المحادثة." : "لديك رسالة جديدة من " + senderName + ".",
                    "New message",
                    senderName.isEmpty() ? "You have a new message in the chat." : "You have a new message from " + senderName + ".",
                    NotificationActionType.OPEN_ENTITY,
                    NotificationEntityType.CHAT,
                    roomId,
                    NotificationSection.CHAT,
                    null
            );
        }
    }

    private ChatMessageResponse mapToResponse(
            ChatMessage message,
            User currentUser
    ) {

        ChatMessageResponse dto = new ChatMessageResponse();

        dto.setId(message.getId());

        dto.setSenderId(message.getSender().getId());
        dto.setSenderName(message.getSender().getFullName());

        dto.setType(message.getType());
        dto.setMessage(message.getMessage());

        // الرسالة المحذوفة: يبقى مكانها في السجل بدون محتواها أو مرفقاتها
        boolean deleted = Boolean.TRUE.equals(message.getDeleted());
        dto.setDeleted(deleted);
        if (deleted) {
            dto.setMessage(null);
        }

        dto.setStatus(message.getReadStatus());

        dto.setMine(
                currentUser != null &&
                        message.getSender() != null &&
                        message.getSender().getId().equals(currentUser.getId())
        );

        dto.setFileUrl(message.getFileUrl());
        dto.setFileName(message.getFileName());
        dto.setFileSize(message.getFileSize());
        dto.setVoiceDuration(message.getVoiceDuration());
        if (deleted) {
            dto.setFileUrl(null);
            dto.setFileName(null);
            dto.setFileSize(null);
            dto.setVoiceDuration(null);
        }

        dto.setCreatedAt(message.getCreatedAt());

        return dto;
    }

    public void markAsRead(
            Integer roomId,
            User currentUser
    ) {

        ChatRoom room = getRoom(roomId, currentUser);

        // قراءة المحادثة تُعلّم إشعارها مقروءًا (فيُرسل إشعار جديد عند الرسالة التالية)
        notificationRepository.markEntityAsRead(currentUser.getId(), NotificationType.CHAT_MESSAGE_RECEIVED,
                room.getId().toString(), LocalDateTime.now());

        List<ChatMessage> messages =
                chatMessageRepository
                        .findByChatRoomOrderByCreatedAtAsc(room);

        for (ChatMessage message : messages) {

            if (message.getSender().getId()
                    .equals(currentUser.getId())) {
                continue;
            }

            if (message.getReadStatus() == ReadStatus.READ) {
                continue;
            }

            message.setReadStatus(ReadStatus.READ);

            chatMessageRepository.save(message);

            messagingTemplate.convertAndSend(
                    "/topic/chat/" + room.getId() + "/read",
                    message.getId()
            );
        }
    }


    public Boolean isOtherUserOnline(
            Integer roomId,
            User currentUser
    ) {

        ChatRoom room = getRoom(roomId, currentUser);

        // الغرف القديمة قد لا تحتوي على userOne / userTwo
        if (room.getUserOne() == null || room.getUserTwo() == null) {
            return false;
        }

        User otherUser;

        if (room.getUserOne().getId().equals(currentUser.getId())) {
            otherUser = room.getUserTwo();
        } else {
            otherUser = room.getUserOne();
        }

        return presenceService.isOnline(
                otherUser.getPhoneNumber()
        );
    }

    public UploadResponse upload(MultipartFile file) {

        String fileUrl =
                fileStorageService.saveFile(file, "chat");

        return new UploadResponse(
                fileUrl,
                file.getOriginalFilename(),
                file.getSize()
        );
    }

    @Transactional
    public void sendSystemMessage(ChatRoom room, String text) {

        // مرسل رسائل النظام: أول أدمن نشط (بدل معرّف ثابت قد لا يوجد في بيئة أخرى)
        User admin = userRepo.findByRoleAndStatus(UserRole.ADMIN, org.example.tears.Enums.UserStatus.ACTIVE)
                .stream()
                .findFirst()
                .orElseThrow(() -> new ApiException("الأدمن غير موجود"));

        ChatMessage message = new ChatMessage();
        message.setChatRoom(room);
        message.setSender(admin);
        message.setType(MessageType.SYSTEM);
        message.setMessage(text);
        message.setCreatedAt(LocalDateTime.now());
        message.setReadStatus(SENT);

        chatMessageRepository.save(message);

        messagingTemplate.convertAndSend(
                "/topic/chat/" + room.getId(),
                mapToResponse(message, admin)
        );
    }

    public void sendTyping(TypingDto dto, String phone) {


        User sender = userRepo.findByPhoneNumber(phone)
                .orElseThrow(() ->
                        new ApiException("المستخدم غير موجود")
                );


        ChatRoom room = getRoom(dto.getRoomId(), sender);


        String destination =
                "/topic/chat/" + room.getId() + "/typing";


        messagingTemplate.convertAndSend(
                destination,
                Map.of(
                        "type", "TYPING",
                        "roomId", room.getId(),
                        "senderId", sender.getId(),
                        "senderName", sender.getFullName(),
                        "typing", dto.getTyping()
                )
        );

    }

    @Transactional
    public void deleteMessage(
            DeleteMessageDto dto,
            String phone
    ) {

        User user = userRepo.findByPhoneNumber(phone)
                .orElseThrow(() -> new ApiException("المستخدم غير موجود"));

        ChatMessage message = chatMessageRepository.findById(dto.getMessageId())
                .orElseThrow(() -> new ApiException("الرسالة غير موجودة"));

        // يجب أن يكون المستخدم من أطراف المحادثة
        getRoom(message.getChatRoom().getId(), user);

        if (Boolean.TRUE.equals(message.getDeleted())) {
            throw new ApiException("الرسالة محذوفة مسبقًا");
        }

        // فقط صاحب الرسالة أو الأدمن
        if (!message.getSender().getId().equals(user.getId())
                && user.getRole() != UserRole.ADMIN) {
            throw new ApiException("غير مصرح لك بحذف الرسالة");
        }

        message.setDeleted(true);

        chatMessageRepository.save(message);

        messagingTemplate.convertAndSend(
                "/topic/chat/" + message.getChatRoom().getId() + "/delete",
                Map.of(
                        "messageId", message.getId()
                )
        );
    }

    @Transactional
    public ChatRoom createDirectRoom(
            User currentUser,
            Integer employeeId
    ) {

        Employee employee = employeeRepository
                .findById(employeeId)
                .orElseThrow(() ->
                        new ApiException("الموظف غير موجود"));

        User otherUser = employee.getUser();

        if (currentUser.getId().equals(otherUser.getId())) {
            throw new ApiException("لا يمكنك مراسلة نفسك");
        }

        return chatRoomRepository
                .findDirectRoom(
                        currentUser.getId(),
                        otherUser.getId()
                )
                .orElseGet(() -> {

                    ChatRoom room = new ChatRoom();

                    room.setUserOne(currentUser);
                    room.setUserTwo(otherUser);
                    room.setStatus(ChatStatus.OPEN);
                    room.setReadStatus(ReadStatus.SENT);

                    return chatRoomRepository.save(room);
                });
    }


    @Transactional
    public void migrateLegacyChatRooms() {

        List<ChatRoom> rooms = chatRoomRepository.findLegacyTicketRooms();

        for (ChatRoom room : rooms) {

            Ticket ticket = room.getTicket();

            if (ticket == null) {
                continue;
            }

            if (ticket.getCustomer() == null
                    || ticket.getCustomer().getUser() == null) {
                continue;
            }

            if (ticket.getAssignedSupportEmployee() == null
                    || ticket.getAssignedSupportEmployee().getUser() == null) {
                continue;
            }

            room.setUserOne(ticket.getCustomer().getUser());
            room.setUserTwo(
                    ticket.getAssignedSupportEmployee().getUser()
            );
        }
    }

    public List<ChatRoomListDto> getMyRooms(User currentUser) {

        List<ChatRoom> rooms =
                chatRoomRepository.findAllRoomsForUser(
                        currentUser.getId()
                );

        List<ChatRoomListDto> response = new java.util.ArrayList<>();

        for (ChatRoom room : rooms) {

            User otherUser = null;

            if (room.getUserOne() != null &&
                    room.getUserOne().getId().equals(currentUser.getId())) {

                otherUser = room.getUserTwo();

            } else if (room.getUserTwo() != null &&
                    room.getUserTwo().getId().equals(currentUser.getId())) {

                otherUser = room.getUserOne();

            } else if (room.getTicket() != null) {

                Ticket ticket = room.getTicket();

                if (ticket.getCustomer() != null &&
                        ticket.getCustomer().getUser() != null &&
                        ticket.getCustomer().getUser().getId()
                                .equals(currentUser.getId())) {

                    if (ticket.getAssignedSupportEmployee() != null) {
                        otherUser =
                                ticket.getAssignedSupportEmployee().getUser();
                    }

                } else if (ticket.getAssignedSupportEmployee() != null &&
                        ticket.getAssignedSupportEmployee().getUser() != null &&
                        ticket.getAssignedSupportEmployee().getUser().getId()
                                .equals(currentUser.getId())) {

                    if (ticket.getCustomer() != null) {
                        otherUser =
                                ticket.getCustomer().getUser();
                    }

                } else if (ticket.getCreatedByEmployee() != null &&
                        ticket.getCreatedByEmployee().getUser() != null &&
                        ticket.getCreatedByEmployee().getUser().getId()
                                .equals(currentUser.getId())) {

                    if (ticket.getAssignedSupportEmployee() != null) {
                        otherUser =
                                ticket.getAssignedSupportEmployee().getUser();
                    }
                }
            }

            ChatMessage lastMessage =
                    chatMessageRepository
                            .findTopByChatRoomOrderByCreatedAtDesc(room);

            long unreadCount =
                    chatMessageRepository
                            .countByChatRoomAndSenderNotAndReadStatus(
                                    room,
                                    currentUser,
                                    ReadStatus.SENT
                            );

            String lastMessageText = null;
            String lastMessageType = null;
            LocalDateTime lastMessageTime = null;

            if (lastMessage != null) {
                lastMessageText = lastMessage.getMessage();

                if (lastMessage.getType() != null) {
                    lastMessageType =
                            lastMessage.getType().name();
                }

                lastMessageTime =
                        lastMessage.getCreatedAt();
            }

            Integer ticketId = null;

            if (room.getTicket() != null) {
                ticketId = room.getTicket().getId();
            }

            Integer otherUserId = null;
            String otherUserName = null;

            if (otherUser != null) {
                otherUserId = otherUser.getId();
                otherUserName = otherUser.getFullName();
            }

            response.add(
                    new ChatRoomListDto(
                            room.getId(),
                            otherUserId,
                            otherUserName,
                            ticketId,
                            lastMessageText,
                            lastMessageType,
                            lastMessageTime,
                            unreadCount
                    )
            );
        }

        return response;
    }

}
