package org.example.backendchatrealtime.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.example.backendchatrealtime.common.ConversationType;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
public class CreateConversationResponse {
    private String id;
    private String name;
    private String conversationAvatar;
    private ConversationType conversationType;
    private List<ParticipantResponse> participantInfo;
    private LocalDateTime createdAt;
}
