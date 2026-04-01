package org.example.backendchatrealtime.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.example.backendchatrealtime.common.ConversationType;

import java.util.List;

public record CreateConversationRequest(
        String name,
        String conversationAvatar,

        @NotNull(message = "Conversation type is required")
        ConversationType conversationType,

        @NotEmpty(message = "Participant ids are required")
        List<String> participantIds
) {
}

