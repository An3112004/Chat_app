package org.example.backendchatrealtime.service;

import lombok.RequiredArgsConstructor;
import org.example.backendchatrealtime.common.ConversationType;
import org.example.backendchatrealtime.dto.request.CreateConversationRequest;
import org.example.backendchatrealtime.dto.response.ConversationDetailResponse;
import org.example.backendchatrealtime.dto.response.CreateConversationResponse;
import org.example.backendchatrealtime.dto.response.PageResponse;
import org.example.backendchatrealtime.entity.Conversation;
import org.example.backendchatrealtime.entity.User;
import org.example.backendchatrealtime.exception.AppException;
import org.example.backendchatrealtime.exception.ErrorCode;
import org.example.backendchatrealtime.mapper.ConversationMapper;
import org.example.backendchatrealtime.repository.ConversationRepository;
import org.example.backendchatrealtime.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final ConversationMapper conversationMapper;

    public CreateConversationResponse createConversation(String creatorId, CreateConversationRequest request) {

        // 1. Lấy danh sách ID người tham gia từ Request
        // Lưu ý: Khởi tạo một ArrayList mới để đảm bảo có thể thêm phần tử (tránh lỗi UnsupportedOperationException nếu list từ request là immutable)
        List<String> participantIds = new ArrayList<>(request.participantIds());

        // Đảm bảo người tạo phải nằm trong danh sách
        if (!participantIds.contains(creatorId)) {
            participantIds.add(creatorId);
        }

        // 2. Truy vấn DB để lấy chi tiết thông tin các User
        List<User> participantInfos = userRepository.findAllById(participantIds);

        // Kiểm tra xem số lượng User tìm thấy có khớp với số lượng ID gửi lên không
        if (participantInfos.size() != participantIds.size()) {
            throw new AppException(ErrorCode.PARTICIPANT_NOT_FOUND);
        }

        ConversationType conversationType = request.conversationType();
        String participantHash = null;

        // 3. Xử lý logic tạo phòng Chat 1-1 (PRIVATE)
        if (conversationType == ConversationType.PRIVATE) {

            // Chat 1-1 bắt buộc chỉ có đúng 2 người
            if (participantInfos.size() != 2) {
                throw new AppException(ErrorCode.INVALID_PARTICIPANT_COUNT);
            }

            List<String> sortedIds = new ArrayList<>();
            for (User user : participantInfos) {
                sortedIds.add(user.getId());
            }
            Collections.sort(sortedIds); // Sắp xếp ID theo thứ tự alphabet
            participantHash = String.join("_", sortedIds); // Nối lại bằng dấu "_"

            // Kiểm tra xem 2 người này đã từng có phòng chat chung chưa
            Optional<Conversation> existingConversation = conversationRepository.findByParticipantHash(participantHash);
            if (existingConversation.isPresent()) {
                // Nếu có rồi thì trả về luôn phòng chat cũ, không tạo mới
                Conversation oldConversation = existingConversation.get();
                return conversationMapper.toConversationResponse(creatorId, oldConversation);
            }
        }

        // 4. Xử lý logic tạo phòng Chat nhóm (GROUP)
        if (conversationType == ConversationType.GROUP) {

            // Chat nhóm bắt buộc phải có tên
            if (request.name() == null || request.name().trim().isEmpty()) {
                throw new AppException(ErrorCode.CONVERSATION_NAME_REQUIRED);
            }

            // Chat nhóm bắt buộc phải có từ 3 người trở lên
            if (participantIds.size() < 3) {
                throw new AppException(ErrorCode.GROUP_CONVERSATION_MINIMUM_THREE_PARTICIPANTS);
            }
        }

        // 5. Khởi tạo đối tượng phòng chat mới
        Conversation newConversation = Conversation.builder()
                .name(request.name())
                .conversationType(conversationType)
                .conversationAvatar(request.conversationAvatar())
                .participantHash(participantHash)
                .createdAt(LocalDateTime.now())
                .build();

        // 6. Thêm từng người tham gia vào phòng chat (Thay thế forEach Method Reference bằng vòng lặp truyền thống)
        for (User user : participantInfos) {
            newConversation.addParticipants(user);
        }

        // 7. Lưu xuống Database (Lưu 1 lần được cả Conversation và ConversationParticipant nhờ Cascade)
        conversationRepository.save(newConversation);

        // 8. Chuyển đổi Entity sang DTO và trả về kết quả
        return conversationMapper.toConversationResponse(creatorId, newConversation);
    }

    public PageResponse<ConversationDetailResponse> getMyConversation(String userId, int page, int size) {

        // 1. Khởi tạo đối tượng phân trang (Spring tính page từ 0, nên phải trừ 1)
        Pageable pageable = PageRequest.of(page - 1, size);

        // 2. Truy vấn lấy ra danh sách các phòng chat (chỉ chứa thông tin cơ bản)
        Page<Conversation> conversationPage = conversationRepository.findAllByUserId(userId, pageable);

        // 3. Tách lấy danh sách các ID của phòng chat
        List<String> conversationIds = new ArrayList<>();
        for (Conversation conversation : conversationPage.getContent()) {
            conversationIds.add(conversation.getId());
        }

        // 4. Giải quyết bài toán N+1: Lấy thông tin người tham gia của tất cả các phòng chat trong 1 câu SQL
        List<Conversation> conversationsWithParticipants;

        if (conversationIds.isEmpty()) {
            conversationsWithParticipants = new ArrayList<>();
        } else {
            conversationsWithParticipants = conversationRepository.findByIdInWithParticipants(conversationIds);
        }

        // 5. Chuyển đổi danh sách Entity sang DTO
        List<ConversationDetailResponse> responses = new ArrayList<>();
        for (Conversation conversation : conversationsWithParticipants) {
            ConversationDetailResponse detailResponse = conversationMapper.toConversationDetailResponse(userId, conversation);
            responses.add(detailResponse);
        }

        // 6. Đóng gói vào PageResponse và trả về Frontend
        return PageResponse.<ConversationDetailResponse>builder()
                .currentPage(page)
                .pageSize(pageable.getPageSize())
                .totalPages(conversationPage.getTotalPages())
                .totalElements(conversationPage.getTotalElements())
                .content(responses)
                .build();
    }
}