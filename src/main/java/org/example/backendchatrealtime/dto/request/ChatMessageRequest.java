package org.example.backendchatrealtime.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.example.backendchatrealtime.common.MessageType;

import java.util.List;

public record ChatMessageRequest(

        String tempId,

        @NotBlank(message = "Conversation id is required")
        String conversationId,

        String content,

        @NotNull(message = "Message type is required")
        MessageType messageType,

        List<MessageMediaRequest> messageMedia
) {
}
