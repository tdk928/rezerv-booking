package bg.rezerv.booking.service;

import bg.rezerv.booking.web.error.ApiException;
import java.time.Duration;
import java.time.Instant;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class SlotLockService {

    private static final Duration TTL = Duration.ofSeconds(10);

    private final StringRedisTemplate redis;

    public SlotLockService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public AutoCloseable lock(Long staffId, Instant startsAt) {
        String key = "lock:slot:" + staffId + ":" + startsAt.toEpochMilli();
        Boolean ok = redis.opsForValue().setIfAbsent(key, "1", TTL);
        if (!Boolean.TRUE.equals(ok)) {
            throw new ApiException(HttpStatus.CONFLICT, "SLOT_LOCKED",
                    "Часът се резервира в момента — опитайте отново");
        }
        return () -> redis.delete(key);
    }
}
