# **💬 Real-time Chat API (Spring Boot & WebSocket)**
- ### Dự án Backend cung cấp hệ thống API và WebSockets cho ứng dụng nhắn tin theo thời gian thực (tương tự Zalo, Messenger). Hỗ trợ chat 1-1, chat nhóm, đính kèm file, và theo dõi trạng thái hoạt động (Online/Offline) với độ trễ tính bằng mili-giây.

### **_🚀 1. Công nghệ sử dụng (Tech Stack)_**
- Ngôn ngữ & Framework: Java 17+, Spring Boot 3.x
- Bảo mật: Spring Security 6, OAuth2 Resource Server, JWT (JSON Web Token) HMAC-SHA512.
- Real-time Communication: Spring WebSocket, STOMP Protocol.
- Cơ sở dữ liệu (Database): MySQL / PostgreSQL, Spring Data JPA, Hibernate.
- Bộ nhớ đệm & Phiên (Cache & Session): Redis, Lettuce.
- Công cụ hỗ trợ: Lombok, Jackson (Custom JSON Formatter cho Database).

### **_🗄️ 2. Cấu trúc Cơ sở dữ liệu (Database Schema)_**
- Hệ thống được thiết kế tối ưu hóa số lượng bảng bằng cách sử dụng cột JSON cho dữ liệu linh hoạt, bao gồm 2 nhóm chính:
- Nhóm Quản lý Người dùng (Identity)
  - users: Lưu thông tin tài khoản (id, email, password, username).
  - roles: Định nghĩa quyền (ROLE_USER, ROLE_ADMIN).
  - user_has_role: Bảng trung gian phân quyền (Many-to-Many).
- Nhóm Chat & Hội thoại (Messaging)
  - conversations: Quản lý phòng chat (1-1 hoặc Nhóm).
  - conversation_participants: Xác định User nào đang ở trong Conversation nào (Kèm thời gian join).
  - chat_messages: Lưu trữ tin nhắn.
  
Điểm nhấn: Các file đính kèm (Hình ảnh, Video) được lưu thẳng vào cột media_files dưới định dạng JSON để tránh phải Join thêm bảng khi truy vấn.

### **_⚙️ 3. Luồng hoạt động cốt lõi (Core Workflows)_**

Luồng 1: Xác thực & Kết nối WebSocket (Handshake & Auth)
- Vì WebSocket không dùng HTTP Filter, bảo mật được xử lý qua Interceptor:
- Client gọi API Login (HTTP) -> Nhận JWT Token.
- Client mở kết nối ws://domain/ws và gửi lệnh CONNECT kèm Header Authorization: Bearer <token>.
- ClientInboundAuthentication đánh chặn, giải mã JWT bằng CustomJwtDecoder.
- Nếu hợp lệ, gán định danh (Principal) cho luồng Socket đó.

Luồng 2: Gửi và Nhận tin nhắn (Real-time Messaging)
- Người gửi gọi API POST /api/v1/chat-messages.
- Hệ thống kiểm tra quyền (có nằm trong phòng chat không) và lưu tin nhắn vào Database.
- Hệ thống cập nhật "Tin nhắn mới nhất" cho phòng chat đó.
- Thông qua SimpMessagingTemplate, Server chủ động đẩy (broadcast) tin nhắn vào kênh /user/{recipientId}/queue/messages của những người nhận.
- Người nhận (đang Subscribe kênh đó) sẽ thấy tin nhắn nảy lên lập tức.

Luồng 3: Trạng thái Online / Offline (User Presence) bằng Redis
- Khi Client kết nối Socket -> SessionConnectEvent kích hoạt -> Thêm sessionId vào một Set trên Redis. Trạng thái: Online.
- Khi Client đóng tab/ngắt mạng -> SessionDisconnectEvent kích hoạt -> Rút sessionId khỏi Set.
- Nếu Set rỗng (Không còn thiết bị nào kết nối) -> Chốt thời gian Instant.now() và lưu vào biến Presence trên Redis. Trạng thái: Hoạt động X phút trước.

### **_🛠️ 4. Hướng dẫn Cài đặt & Khởi chạy (Dành cho Developer)_**

Yêu cầu môi trường (Prerequisites) : 
- Java JDK 17 hoặc mới hơn.
- Maven.
- Database Server (MySQL/PostgreSQL).
- Redis Server (Bắt buộc phải có để chạy tính năng Session)
- Cấu hình biến môi trường (application.yml) : Tạo hoặc sửa file application.yml với các thông số sau

spring:
application:
name: CHAT-APPLICATION

    datasource:
        driver-class-name: com.mysql.cj.jdbc.Driver
        url: jdbc:mysql://localhost:3306/ten_db
        username: 
        password: 

    jpa:
        hibernate:
            ddl-auto: update
        properties:
            hibernate:
                type:
                    json_format_mapper: org.example.backendchatrealtime.config.CustomHibernateJsonFormatter

    data:
        redis:
            host: localhost
            port: 6379

    jwt:
    secret-key: yfH1x5azlrE4we6XsVsZq3rd/0pdv15bm966IauAclguJzbzMEOspCAyoxHoVzfiKgn9d8eol5Qwk45Nw0qlpyDoDKKGByc6+Cz0yFRb9O0=

- Khởi chạy dự án
- 
        mvn clean install
        mvn spring-boot:run
- 
### _**🔌 5. Hướng dẫn tích hợp cho Frontend (Tài liệu API & Socket)**_

(Đoạn này cực kỳ quan trọng để Frontend team biết cách kết nối với code của bạn)

1. HTTP APIs chính
- POST /api/v1/conversations: Tạo cuộc trò chuyện mới.
- GET /api/v1/conversations/my-conversation: Lấy danh sách phòng chat (Có phân trang).
- POST /api/v1/chat-messages: Gửi tin nhắn.
- GET /api/v1/chat-messages/conversations/{id}/messages: Tải lịch sử tin nhắn.

2. Cấu hình STOMP WebSocket
- Broker URL: ws://localhost:8080/ws
- Connect Headers: Bắt buộc có Authorization: Bearer <jwt_token>
- Kênh lắng nghe (Subscribe) tin nhắn 1-1 & Nhóm: Frontend cần subscribe vào địa chỉ: /user/queue/messages (Spring sẽ tự động map luồng này về đúng UserID đang đăng nhập).