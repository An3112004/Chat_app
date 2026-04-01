package org.example.backendchatrealtime.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.backendchatrealtime.dto.request.LoginRequest;
import org.example.backendchatrealtime.dto.response.ApiResponse;
import org.example.backendchatrealtime.dto.response.LoginResponse;
import org.example.backendchatrealtime.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authenticationService;

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@RequestBody @Valid LoginRequest request) {
        var data = authenticationService.login(request);

        return ApiResponse.<LoginResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Login successfully")
                .data(data)
                .build();
    }
}
