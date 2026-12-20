package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.redis;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import io.github.erikamarrazzo1.boxoffice.booking.application.SeatHolds;

@Component
class RedisSeatHolds implements SeatHolds {

    /** Check and delete must be atomic, or we could delete a hold that another booking has just taken. */
    private static final RedisScript<Long> RELEASE = RedisScript.of("""
            if redis.call('get', KEYS[1]) == ARGV[1] then
                return redis.call('del', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    RedisSeatHolds(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean tryHold(UUID seatId, UUID bookingId, Duration duration) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key(seatId), bookingId.toString(), duration));
    }

    @Override
    public void release(UUID seatId, UUID bookingId) {
        redis.execute(RELEASE, List.of(key(seatId)), bookingId.toString());
    }

    private static String key(UUID seatId) {
        return "seat-hold:" + seatId;
    }

}
