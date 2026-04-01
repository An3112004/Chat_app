package org.example.backendchatrealtime.mapper;

import lombok.RequiredArgsConstructor;
import org.example.backendchatrealtime.common.ConversationType;
import org.example.backendchatrealtime.dto.response.ConversationDetailResponse;
import org.example.backendchatrealtime.dto.response.CreateConversationResponse;
import org.example.backendchatrealtime.dto.response.ParticipantResponse;
import org.example.backendchatrealtime.entity.Conversation;
import org.example.backendchatrealtime.entity.ConversationParticipant;
import org.example.backendchatrealtime.entity.User;
import org.example.backendchatrealtime.service.UserSessionService;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ConversationMapper {

    private final UserSessionService userSessionService;

    /**
     * Chuyển đổi Entity sang DTO khi VỪA TẠO MỚI phòng chat
     */
    public CreateConversationResponse toConversationResponse(String currentUserId, Conversation conversation) {
        ConversationType conversationType = conversation.getConversationType();

        // 1. Chuyển đổi danh sách người tham gia
        List<ParticipantResponse> participantResponses = new ArrayList<>();
        for (ConversationParticipant participant : conversation.getParticipants()) {
            User user = participant.getUser();
            ParticipantResponse pResponse = ParticipantResponse.builder()
                    .userId(user.getId())
                    .username(user.getUsername())
                    .build();
            participantResponses.add(pResponse);
        }

        // 2. Khởi tạo đối tượng trả về cơ bản
        CreateConversationResponse response = CreateConversationResponse.builder()
                .id(conversation.getId())
                .conversationType(conversationType)
                .participantInfo(participantResponses)
                .createdAt(conversation.getCreatedAt())
                .build();

        // 3. Xác định tên phòng chat (là tên của người đối diện)
        String resolvedName = resolveConversationName(currentUserId, conversation);
        response.setName(resolvedName);

        // 4. Xử lý ảnh đại diện (Chỉ chat nhóm mới có Avatar riêng)
        if (conversationType != ConversationType.PRIVATE) {
            response.setConversationAvatar(conversation.getConversationAvatar());
        }

        return response;
    }

    /**
     * Chuyển đổi Entity sang DTO khi LẤY CHI TIẾT/DANH SÁCH phòng chat
     */
    public ConversationDetailResponse toConversationDetailResponse(String currentUserId, Conversation conversation) {
        ConversationType conversationType = conversation.getConversationType();

        // 1. Chuyển đổi danh sách người tham gia
        List<ParticipantResponse> participantResponses = new ArrayList<>();
        for (ConversationParticipant participant : conversation.getParticipants()) {
            User user = participant.getUser();
            ParticipantResponse pResponse = ParticipantResponse.builder()
                    .userId(user.getId())
                    .username(user.getUsername())
                    .build();
            participantResponses.add(pResponse);
        }

        // 2. Khởi tạo đối tượng trả về (Bao gồm cả thông tin tin nhắn cuối cùng)
        ConversationDetailResponse response = ConversationDetailResponse.builder()
                .id(conversation.getId())
                .conversationType(conversationType)
                .participantInfo(participantResponses)
                .lastMessageId(conversation.getLastMessageId())
                .lastMessageContent(conversation.getLastMessageContent())
                .lastMessageTime(conversation.getLastMessageTime())
                .createdAt(conversation.getCreatedAt())
                .build();

        // 3. Xác định tên phòng chat
        String resolvedName = resolveConversationName(currentUserId, conversation);
        response.setName(resolvedName);

        // 4. Xử lý trạng thái Online / Offline (Tách logic rõ ràng ra 2 nhánh)
        if (conversationType == ConversationType.PRIVATE) {
            // Nhánh 4.1: Chat 1-1 -> Cần tìm người còn lại để xem họ có online không
            User otherUser = null;

            // Tìm đối tác trò chuyện (người có ID khác với currentUserId)
            for (ConversationParticipant participant : conversation.getParticipants()) {
                if (!participant.getUser().getId().equals(currentUserId)) {
                    otherUser = participant.getUser();
                    break; // Đã tìm thấy người đối diện thì dừng vòng lặp
                }
            }

            // Nếu tìm thấy người đối diện, lấy thông tin trạng thái của họ
            if (otherUser != null) {
                String otherUserId = otherUser.getId();

                // Kiểm tra xem họ có đang online không
                boolean isOnline = userSessionService.isOnline(otherUserId);
                response.setIsOnline(isOnline);

                // Lấy thời gian truy cập cuối cùng và format lại (ví dụ: "5 phút trước")
                var presenceOpt = userSessionService.getPresence(otherUserId);
                if (presenceOpt.isPresent()) {
                    Instant lastOnlineAt = presenceOpt.get().getLastOnlineAt();
                    response.setLastOnlineAt(formatLastOnlineAt(lastOnlineAt));
                } else {
                    response.setLastOnlineAt(null);
                }
            }
        } else {
            // Nhánh 4.2: Chat nhóm -> Chỉ cần CÓ MỘT người khác online là nhóm sáng đèn
            boolean isAnyMemberOnline = false;

            for (ConversationParticipant participant : conversation.getParticipants()) {
                String memberId = participant.getUser().getId();

                // Bỏ qua bản thân mình, chỉ check người khác
                if (!memberId.equals(currentUserId)) {
                    if (userSessionService.isOnline(memberId)) {
                        isAnyMemberOnline = true;
                        break; // Đã có ít nhất 1 người online thì không cần check tiếp
                    }
                }
            }

            response.setIsOnline(isAnyMemberOnline);
        }

        // 5. Cài đặt Avatar cho chat nhóm
        if (conversationType != ConversationType.PRIVATE) {
            response.setConversationAvatar(conversation.getConversationAvatar());
        }

        return response;
    }

    /**
     * Xác định tên phòng chat hiển thị trên màn hình người dùng
     */
    private String resolveConversationName(String currentUserId, Conversation conversation) {

        // Nếu là Chat 1-1, tên phòng chat là TÊN CỦA NGƯỜI ĐỐI DIỆN
        if (conversation.getConversationType() == ConversationType.PRIVATE) {

            for (ConversationParticipant participant : conversation.getParticipants()) {
                User user = participant.getUser();
                // Tìm người không phải là mình
                if (!user.getId().equals(currentUserId)) {
                    return user.getUsername(); // Lấy tên người đó làm tên phòng
                }
            }
            return null; // Trả về null nếu xảy ra lỗi logic không tìm thấy đối tác
        }

        // Nếu là Chat nhóm, trả về tên nhóm đã lưu trong Database
        return conversation.getName();
    }

    /**
     * Dịch thời gian (Timestamp) sang chuỗi văn bản thân thiện với người dùng
     */
    private String formatLastOnlineAt(Instant lastOnlineAt) {
        if (lastOnlineAt == null) {
            return null;
        }

        // Tính khoảng thời gian từ lúc offline đến thời điểm hiện tại
        long minutes = Duration.between(lastOnlineAt, Instant.now()).toMinutes();

        // Phân cấp trả về văn bản
        if (minutes < 1) {
            return "Vừa hoạt động xong";
        }
        if (minutes < 60) {
            return "Hoạt động " + minutes + " phút trước";
        }
        if (minutes < 1440) { // 1440 phút = 24 giờ
            long hours = minutes / 60;
            return "Hoạt động " + hours + " giờ trước";
        }

        // Nếu quá 24h thì quy ra ngày
        long days = minutes / 1440;
        return "Hoạt động " + days + " ngày trước";
    }

}