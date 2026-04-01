package org.example.backendchatrealtime.dto.request;

public record MessageMediaRequest(
        String fileName,
        String fileType,
        String thumbnailUrl
) {
}
