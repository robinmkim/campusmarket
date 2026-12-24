package com.example.campusmarket.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.campusmarket.config.AppProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class LoginLimiterTest {
    @Test
    void loginStillWorksWhenRedisIsDown() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnectionFailureException down = new RedisConnectionFailureException("down");
        when(redis.opsForValue()).thenThrow(down);
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenThrow(down);
        when(redis.delete(anyString())).thenThrow(down);
        LoginLimiter limiter = new LoginLimiter(redis, new AppProperties("campus.example", 4, null,
                new AppProperties.LoginLimit(5, Duration.ofMinutes(15)), null));

        assertThatCode(() -> {
            limiter.checkAllowed("a@campus.example");
            limiter.recordFailure("a@campus.example");
            limiter.reset("a@campus.example");
        }).doesNotThrowAnyException();
    }
}
