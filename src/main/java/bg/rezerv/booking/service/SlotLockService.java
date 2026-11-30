package bg.rezerv.booking.service;

import bg.rezerv.booking.web.error.ApiException;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Кратък Redis lock, за да не запазят два клиента един и същ слот едновременно. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SlotLockService {

    private static final Duration TTL = Duration.ofSeconds(10);

    private final StringRedisTemplate redis;

    /** Заема слота за 10 секунди. Вторият опит получава SLOT_LOCKED. */
    public AutoCloseable lock(Long staffId, Instant startsAt) {
        String key = "lock:slot:" + staffId + ":" + startsAt.toEpochMilli();
        Boolean ok = redis.opsForValue().setIfAbsent(key, "1", TTL);
        if (!Boolean.TRUE.equals(ok)) {
            log.warn("Slot already locked staffId={} startsAt={}", staffId, startsAt);
            throw new ApiException(HttpStatus.CONFLICT, "SLOT_LOCKED",
                    "Часът се резервира в момента — опитайте отново");
        }
        log.info("Locked slot staffId={} startsAt={}", staffId, startsAt);
        return () -> redis.delete(key);
    }
}
