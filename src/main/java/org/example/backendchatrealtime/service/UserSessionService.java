package org.example.backendchatrealtime.service;

import lombok.RequiredArgsConstructor;
import org.example.backendchatrealtime.entity.UserPresence;
import org.example.backendchatrealtime.entity.UserSession;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserSessionService {

    // Định nghĩa các Tiền tố (Prefix) để phân loại dữ liệu trong Redis tránh trùng lặp
    private static final String SESSION_PREFIX  = "ws:session:";        // Key lưu chi tiết 1 phiên kết nối
    private static final String USER_SESSIONS   = "ws:user:%s:sessions"; // Key lưu danh sách phiên của 1 User
    private static final String PRESENCE_PREFIX = "ws:presence:";       // Key lưu thời gian truy cập cuối cùng

    // Cài đặt thời gian sống (Time-To-Live) cho dữ liệu trên Redis để dọn rác tự động
    private static final Duration SESSION_TTL  = Duration.ofHours(24);  // Session rác sẽ tự xóa sau 24h
    private static final Duration PRESENCE_TTL = Duration.ofDays(30);   // Thời gian offline tự xóa sau 30 ngày

    private final RedisTemplate<String, Object> redisTemplate;
    private final JsonMapper jsonMapper;

    /**
     * Hàm này được gọi khi Client vừa KẾT NỐI WebSocket thành công.
     */
    public void saveSession(String userId, String sessionId) {

        // 1. Tạo đối tượng phiên làm việc (Session)
        UserSession userSession = UserSession.builder()
                .userId(userId)
                .sessionId(sessionId)
                .connectedAt(Instant.now())
                .build();

        // 2. Lưu chi tiết Session vào Redis (Ví dụ key: ws:session:abc-123)
        String sessionDetailKey = SESSION_PREFIX + sessionId;
        redisTemplate.opsForValue().set(sessionDetailKey, userSession, SESSION_TTL);

        // 3. Giải quyết bài toán Đa thiết bị: Thêm sessionId này vào "Danh sách các thiết bị đang mở" của User
        // Ví dụ key: ws:user:user-A:sessions
        String userSessionsKey = String.format(USER_SESSIONS, userId);

        // Dùng opsForSet() vì Set đảm bảo không lưu trùng sessionId
        redisTemplate.opsForSet().add(userSessionsKey, sessionId);

        // Gia hạn thời gian sống cho cái danh sách này
        redisTemplate.expire(userSessionsKey, SESSION_TTL);
    }

    /**
     * Hàm này được gọi khi Client NGẮT KẾT NỐI WebSocket (đóng tab, tắt mạng...).
     */
    public void removeSession(String userId, String sessionId) {

        // 1. Xóa chi tiết của phiên kết nối này trên Redis
        String sessionDetailKey = SESSION_PREFIX + sessionId;
        redisTemplate.delete(sessionDetailKey);

        // 2. Rút sessionId này ra khỏi "Danh sách các thiết bị đang mở" của User
        String userSessionsKey = String.format(USER_SESSIONS, userId);
        redisTemplate.opsForSet().remove(userSessionsKey, sessionId);

        // 3. BƯỚC QUAN TRỌNG NHẤT: Kiểm tra xem User này đã thực sự Offline chưa?
        // (Nếu họ còn thiết bị khác đang kết nối thì isOnline() vẫn sẽ trả về true)
        boolean isTotallyOffline = !isOnline(userId);

        if (isTotallyOffline) {
            // Nếu không còn thiết bị nào online, ghi nhận thời gian "Vừa thoát"
            UserPresence userPresence = UserPresence.builder()
                    .userId(userId)
                    .lastOnlineAt(Instant.now()) // Chốt mốc thời gian ngay lúc này
                    .build();

            String presenceKey = PRESENCE_PREFIX + userId;
            // Lưu vào Redis, hiển thị cho người khác biết là "Hoạt động vài giây trước"
            redisTemplate.opsForValue().set(presenceKey, userPresence, PRESENCE_TTL);
        }
    }

    /**
     * Hàm này kiểm tra xem User có đang Online (chấm xanh) hay không.
     * Logic: Chỉ cần "Danh sách các thiết bị đang mở" có lớn hơn 0, nghĩa là đang Online.
     */
    public boolean isOnline(String userId) {
        String userSessionsKey = String.format(USER_SESSIONS, userId);

        // Đếm số lượng thiết bị đang kết nối trong Set
        Long activeDeviceCount = redisTemplate.opsForSet().size(userSessionsKey);

        // Nếu khác null và lớn hơn 0 -> Online
        return activeDeviceCount != null && activeDeviceCount > 0;
    }

    /**
     * Hàm này lấy ra thời gian "Hoạt động cuối cùng" của User khi họ đang Offline.
     */
    public Optional<UserPresence> getPresence(String userId) {
        String presenceKey = PRESENCE_PREFIX + userId;

        // Lấy dữ liệu thô từ Redis
        Object rawData = redisTemplate.opsForValue().get(presenceKey);

        // Nếu không có dữ liệu (có thể do đã quá 30 ngày chưa vào app)
        if (rawData == null) {
            return Optional.empty();
        }

        // Chuyển đổi dữ liệu thô thành đối tượng UserPresence thông qua Jackson Mapper
        UserPresence presence = jsonMapper.convertValue(rawData, UserPresence.class);
        return Optional.of(presence);
    }
}