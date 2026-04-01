package org.example.backendchatrealtime.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
public class RedisConfiguration {

    // Lấy thông tin Host từ file cấu hình (mặc định là localhost nếu không có)
    @Value("${spring.data.redis.host:localhost}")
    private String redisHost;

    // Lấy thông tin Port từ file cấu hình (mặc định là 6379)
    @Value("${spring.data.redis.port:6379}")
    private int redisPort;

    /**
     * Tạo "Đường ống" kết nối vật lý đến server Redis
     */
    @Bean
    public RedisConnectionFactory redisConnectionFactory() {
        // Cấu hình Redis chạy ở chế độ Đơn (Standalone) - không phải Cluster hay Sentinel
        RedisStandaloneConfiguration standaloneConfig = new RedisStandaloneConfiguration(redisHost, redisPort);

        // Sử dụng Lettuce làm Driver kết nối
        return new LettuceConnectionFactory(standaloneConfig);
    }

    /**
     * Tạo "Công cụ thao tác" (Template) để lưu/đọc dữ liệu
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {

        RedisTemplate<String, Object> template = new RedisTemplate<>();

        // Gắn đường ống kết nối vào công cụ này
        template.setConnectionFactory(connectionFactory);

        // --- CẤU HÌNH CÁCH CHUYỂN ĐỔI DỮ LIỆU (SERIALIZATION) ---

        // 1. Cấu hình cho KEY (Chìa khóa): Biến KEY thành dạng String (Văn bản thuần)
        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        template.setKeySerializer(stringSerializer);        // Cho các Key thông thường (như "ws:session:123")
        template.setHashKeySerializer(stringSerializer);    // Cho các Key nằm trong cấu trúc Hash của Redis

        // 2. Cấu hình cho VALUE (Dữ liệu): Biến Java Object thành JSON
        GenericJacksonJsonRedisSerializer jsonSerializer = GenericJacksonJsonRedisSerializer.builder().build();
        template.setValueSerializer(jsonSerializer);        // Cho Value thông thường (như đối tượng UserSession)
        template.setHashValueSerializer(jsonSerializer);    // Cho Value nằm trong cấu trúc Hash

        // Đảm bảo tất cả các thuộc tính cấu hình ở trên được áp dụng an toàn trước khi trả về
        template.afterPropertiesSet();

        return template;
    }
}