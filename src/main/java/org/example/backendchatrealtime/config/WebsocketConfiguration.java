package org.example.backendchatrealtime.config;

import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebsocketConfiguration implements WebSocketMessageBrokerConfigurer {

    private final WebsocketHandshake websocketHandshake;
    private final ClientInboundAuthentication clientInboundAuthentication;

    /**
     * Mở cổng kết nối chính
     */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws") // Frontend sẽ gọi ws://domain/ws
                .setAllowedOrigins("http://localhost:3000") // Chỉ cho phép Frontend Web gọi vào
                .addInterceptors(websocketHandshake);       // Đi qua trạm kiểm soát Handshake
    }

    /**
     * Cấu hình Bưu điện (Message Broker)
     */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        // Hòm thư đầu ra (Server gửi xuống Client)
        config.enableSimpleBroker("/topic", "/queue");

        // Tiền tố đầu vào (Client gửi lên Server) -> Ví dụ: Frontend gửi "/app/chat"
        config.setApplicationDestinationPrefixes("/app");

        // Tiền tố dành riêng cho việc gửi tin nhắn cá nhân (1-1)
        config.setUserDestinationPrefix("/user");
    }

    /**
     * Đăng ký Bảo vệ gác cổng cho các gói tin đi vào
     */
    @Override
    public void configureClientInboundChannel(@NonNull ChannelRegistration registration) {
        // Mỗi khi có tin nhắn bay vào từ Client, đưa nó qua lớp Security kiểm tra Token
        registration.interceptors(clientInboundAuthentication);
    }
}

