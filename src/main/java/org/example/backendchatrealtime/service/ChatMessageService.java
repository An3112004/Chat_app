package org.example.backendchatrealtime.service;

import lombok.RequiredArgsConstructor;
import org.example.backendchatrealtime.dto.request.ChatMessageRequest;
import org.example.backendchatrealtime.dto.request.MessageMediaRequest;
import org.example.backendchatrealtime.dto.response.ChatMessageResponse;
import org.example.backendchatrealtime.dto.response.MessageMediaResponse;
import org.example.backendchatrealtime.dto.response.PageResponse;
import org.example.backendchatrealtime.entity.*;
import org.example.backendchatrealtime.exception.AppException;
import org.example.backendchatrealtime.exception.ErrorCode;
import org.example.backendchatrealtime.repository.ChatMessageRepository;
import org.example.backendchatrealtime.repository.ConversationRepository;
import org.example.backendchatrealtime.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private final ChatMessageRepository chatMessageRepository;
    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate simpMessagingTemplate;

    @Transactional(rollbackFor = Exception.class)
    public ChatMessageResponse sendChatMessage(String senderId, ChatMessageRequest request) {

        // 1. Kiểm tra Người gửi có tồn tại không
        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        // 2. Kiểm tra Phòng chat có tồn tại VÀ Người gửi có nằm trong phòng đó không
        Conversation conversation = conversationRepository.findByIdAndMember(request.conversationId(), senderId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_CONVERSATION_MEMBER));

        // 3. Xử lý danh sách File đính kèm (Media)
        List<MessageMedia> mediaEntities = new ArrayList<>();
        if (request.messageMedia() != null && !request.messageMedia().isEmpty()) {
            for (MessageMediaRequest mediaReq : request.messageMedia()) {
                MessageMedia media = MessageMedia.builder()
                        .fileName(mediaReq.fileName())
                        .fileType(mediaReq.fileType())
                        .thumbnailUrl(mediaReq.thumbnailUrl())
                        .build();
                mediaEntities.add(media);
            }
        }

        // 4. Tạo đối tượng Tin nhắn mới
        ChatMessage message = ChatMessage.builder()
                .conversation(conversation)
                .sender(sender)
                .content(request.content())
                .messageType(request.messageType())
                .mediaFiles(mediaEntities) // Nhúng danh sách file vào đây
                .build();

        // 5. Lưu tin nhắn vào Database
        chatMessageRepository.save(message);

        // 6. Cập nhật nội dung tin nhắn cuối cùng cho phòng chat (để hiển thị ở danh sách)
        conversation.setLastMessageId(message.getId());
        conversation.setLastMessageContent(message.getContent());
        conversation.setLastMessageTime(message.getSentAt());
        conversationRepository.save(conversation);

        // 7. Chuẩn bị dữ liệu DTO để gửi trả về và phát sóng
        List<MessageMediaResponse> mediaResponses = new ArrayList<>();
        for (MessageMedia media : message.getMediaFiles()) {
            MessageMediaResponse mediaRes = MessageMediaResponse.builder()
                    .fileName(media.getFileName())
                    .fileType(media.getFileType())
                    .thumbnailUrl(media.getThumbnailUrl())
                    .uploadedAt(media.getUploadedAt())
                    .build();
            mediaResponses.add(mediaRes);
        }

        ChatMessageResponse response = ChatMessageResponse.builder()
                .id(message.getId())
                .tempId(request.tempId())
                .conversationId(conversation.getId())
                .conversationAvatar(conversation.getConversationAvatar())
                .senderId(sender.getId())
                .senderName(sender.getUsername())
                .content(message.getContent())
                .messageType(message.getMessageType())
                .messageMedia(mediaResponses)
                .build();

        // 8. Phát sóng tin nhắn (WebSocket) tới các thành viên khác
        for (ConversationParticipant participant : conversation.getParticipants()) {
            String recipientId = participant.getUser().getId();

            // Không gửi lại cho chính người gửi
            if (!recipientId.equals(senderId)) {
                // Đẩy tin nhắn vào kênh cá nhân của từng người nhận
                simpMessagingTemplate.convertAndSendToUser(recipientId, "/queue/messages", response);
            }
        }

        return response;
    }

    public PageResponse<ChatMessageResponse> getMessagesByConversationId(String conversationId, int page, int size) {

        // 1. Lấy thông tin User hiện tại từ Security Context
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        String currentUserId = authentication.getName();

        // 2. Kiểm tra xem User này có quyền xem phòng chat không
        Conversation conversation = conversationRepository.findByIdAndMember(conversationId, currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_CONVERSATION_MEMBER));

        // 3. Truy vấn phân trang tin nhắn (Sắp xếp giảm dần theo thời gian gửi)
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "sentAt"));
        Page<ChatMessage> chatMessagePage = chatMessageRepository.findByConversationId(conversationId, pageable);

        // 4. Chuyển đổi dữ liệu từ Entity sang DTO
        List<ChatMessageResponse> responseList = new ArrayList<>();
        for (ChatMessage message : chatMessagePage.getContent()) {

            // 4.1. Chuyển đổi phần file đính kèm
            List<MessageMediaResponse> mediaResponses = new ArrayList<>();
            for (MessageMedia media : message.getMediaFiles()) {
                MessageMediaResponse mediaRes = MessageMediaResponse.builder()
                        .fileName(media.getFileName())
                        .fileType(media.getFileType())
                        .thumbnailUrl(media.getThumbnailUrl())
                        .uploadedAt(media.getUploadedAt())
                        .build();
                mediaResponses.add(mediaRes);
            }

            // 4.2. Khởi tạo đối tượng tin nhắn trả về
            ChatMessageResponse response = ChatMessageResponse.builder()
                    .id(message.getId())
                    .conversationId(conversation.getId())
                    .conversationAvatar(conversation.getConversationAvatar())
                    .senderId(message.getSender().getId())
                    .senderName(message.getSender().getUsername())
                    .content(message.getContent())
                    .messageType(message.getMessageType())
                    .messageMedia(mediaResponses)
                    .build();

            responseList.add(response);
        }

        // 5. Đóng gói kết quả phân trang và trả về
        return PageResponse.<ChatMessageResponse>builder()
                .currentPage(page)
                .pageSize(pageable.getPageSize())
                .totalPages(chatMessagePage.getTotalPages())
                .totalElements(chatMessagePage.getTotalElements())
                .content(responseList)
                .build();
    }
}
