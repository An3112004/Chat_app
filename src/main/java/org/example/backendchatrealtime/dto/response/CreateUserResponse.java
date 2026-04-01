package org.example.backendchatrealtime.dto.response;

import lombok.*;

@Getter
@Setter
@Builder
public class CreateUserResponse {
    private String username;
    private String email;
}
