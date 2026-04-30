package com.olderadmin.service;

import com.olderadmin.model.ActivityOccurrence;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ActivityBookingStockService {

    private static final DefaultRedisScript<Long> RESERVE_SCRIPT = new DefaultRedisScript<>(
            """
            local status = redis.call('HGET', KEYS[1], 'status')
            if not status then
              return -4
            end
            if status ~= 'PUBLISHED' and status ~= 'FULL' then
              return -3
            end
            if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
              return 2
            end
            local total = tonumber(redis.call('HGET', KEYS[1], 'total') or '0')
            local booked = tonumber(redis.call('HGET', KEYS[1], 'booked') or '0')
            local seat = tonumber(ARGV[2])
            if total - booked < seat then
              return 0
            end
            booked = booked + seat
            redis.call('HSET', KEYS[1], 'booked', booked)
            redis.call('HSET', KEYS[1], 'remaining', total - booked)
            if booked >= total then
              redis.call('HSET', KEYS[1], 'status', 'FULL')
            end
            redis.call('SADD', KEYS[2], ARGV[1])
            local ttl = tonumber(ARGV[3])
            if ttl > 0 then
              redis.call('EXPIRE', KEYS[1], ttl)
              redis.call('EXPIRE', KEYS[2], ttl)
            end
            return 1
            """,
            Long.class
    );

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            """
            local total = tonumber(redis.call('HGET', KEYS[1], 'total') or '0')
            local booked = tonumber(redis.call('HGET', KEYS[1], 'booked') or '0')
            local seat = tonumber(ARGV[2])
            if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
              redis.call('SREM', KEYS[2], ARGV[1])
              booked = booked - seat
              if booked < 0 then
                booked = 0
              end
              redis.call('HSET', KEYS[1], 'booked', booked)
              redis.call('HSET', KEYS[1], 'remaining', total - booked)
            end
            if booked < total then
              redis.call('HSET', KEYS[1], 'status', 'PUBLISHED')
            end
            local ttl = tonumber(ARGV[3])
            if ttl > 0 then
              redis.call('EXPIRE', KEYS[1], ttl)
              redis.call('EXPIRE', KEYS[2], ttl)
            end
            return 1
            """,
            Long.class
    );

    private final StringRedisTemplate stringRedisTemplate;

    public ReserveResult reserve(ActivityOccurrence occurrence, Long userId, int seatCount) {
        try {
            refreshOccurrenceStock(occurrence);
            Long result = stringRedisTemplate.execute(
                    RESERVE_SCRIPT,
                    List.of(stockKey(occurrence.getId()), userSetKey(occurrence.getId())),
                    String.valueOf(userId),
                    String.valueOf(seatCount),
                    String.valueOf(resolveTtlSeconds(occurrence))
            );
            return mapReserveResult(result);
        } catch (RuntimeException ex) {
            return ReserveResult.redisUnavailable();
        }
    }

    public ReleaseResult release(ActivityOccurrence occurrence, Long userId, int seatCount) {
        try {
            refreshOccurrenceStock(occurrence);
            stringRedisTemplate.execute(
                    RELEASE_SCRIPT,
                    List.of(stockKey(occurrence.getId()), userSetKey(occurrence.getId())),
                    String.valueOf(userId),
                    String.valueOf(seatCount),
                    String.valueOf(resolveTtlSeconds(occurrence))
            );
            return ReleaseResult.success();
        } catch (RuntimeException ex) {
            return ReleaseResult.redisUnavailable();
        }
    }

    public void refreshOccurrenceStock(ActivityOccurrence occurrence) {
        try {
            Map<String, String> values = Map.of(
                    "total", String.valueOf(occurrence.getCapacityTotal()),
                    "booked", String.valueOf(occurrence.getCapacityBooked()),
                    "remaining", String.valueOf(Math.max(occurrence.getCapacityTotal() - occurrence.getCapacityBooked(), 0)),
                    "status", occurrence.getOccurrenceStatus(),
                    "version", String.valueOf(occurrence.getVersionNo())
            );
            String stockKey = stockKey(occurrence.getId());
            stringRedisTemplate.opsForHash().putAll(stockKey, values);
            Duration ttl = resolveTtl(occurrence);
            if (!ttl.isNegative() && !ttl.isZero()) {
                stringRedisTemplate.expire(stockKey, ttl);
                stringRedisTemplate.expire(userSetKey(occurrence.getId()), ttl);
            }
        } catch (RuntimeException ignored) {
        }
    }

    public void evictOccurrenceUserMarker(Long occurrenceId, Long userId) {
        try {
            stringRedisTemplate.opsForSet().remove(userSetKey(occurrenceId), String.valueOf(userId));
        } catch (RuntimeException ignored) {
        }
    }

    private ReserveResult mapReserveResult(Long result) {
        if (result == null) {
            return ReserveResult.redisUnavailable();
        }
        return switch (result.intValue()) {
            case 1 -> ReserveResult.success();
            case 0 -> ReserveResult.soldOut();
            case 2 -> ReserveResult.duplicated();
            case -3 -> ReserveResult.notBookable();
            default -> ReserveResult.redisUnavailable();
        };
    }

    private Duration resolveTtl(ActivityOccurrence occurrence) {
        LocalDateTime expireTime = occurrence.getEndTime() == null
                ? LocalDateTime.now().plusDays(3)
                : occurrence.getEndTime().plusDays(3);
        return Duration.between(LocalDateTime.now(), expireTime);
    }

    private long resolveTtlSeconds(ActivityOccurrence occurrence) {
        return Math.max(resolveTtl(occurrence).getSeconds(), 60);
    }

    private String stockKey(Long occurrenceId) {
        return "activity:occurrence:stock:" + occurrenceId;
    }

    private String userSetKey(Long occurrenceId) {
        return "activity:occurrence:booked-users:" + occurrenceId;
    }

    @Getter
    @RequiredArgsConstructor(staticName = "of")
    public static class ReserveResult {
        private final boolean success;
        private final boolean duplicated;
        private final boolean soldOut;
        private final boolean notBookable;
        private final boolean redisUnavailable;

        public static ReserveResult success() {
            return of(true, false, false, false, false);
        }

        public static ReserveResult duplicated() {
            return of(false, true, false, false, false);
        }

        public static ReserveResult soldOut() {
            return of(false, false, true, false, false);
        }

        public static ReserveResult notBookable() {
            return of(false, false, false, true, false);
        }

        public static ReserveResult redisUnavailable() {
            return of(false, false, false, false, true);
        }
    }

    @Getter
    @RequiredArgsConstructor(staticName = "of")
    public static class ReleaseResult {
        private final boolean success;
        private final boolean redisUnavailable;

        public static ReleaseResult success() {
            return of(true, false);
        }

        public static ReleaseResult redisUnavailable() {
            return of(false, true);
        }
    }
}
