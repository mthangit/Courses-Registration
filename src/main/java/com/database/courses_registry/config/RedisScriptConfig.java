package com.database.courses_registry.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;

@Configuration
public class RedisScriptConfig {

    @Bean("courseRegistrationScript")
    public DefaultRedisScript<List> courseRegistrationScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("redis-scripts/course-registration.lua"));
        script.setResultType(List.class);
        return script;
    }

    @Bean("batchRegistrationScript")
    public DefaultRedisScript<List> batchRegistrationScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("redis-scripts/course-batch-registration.lua"));
        script.setResultType(List.class);
        return script;
    }

    @Bean("incrementScript")
    public DefaultRedisScript<Long> incrementScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText("local current = redis.call('GET', KEYS[1]) if not current then redis.call('SET', KEYS[1], '0') current = '0' end local new = tonumber(current) + 1 redis.call('SET', KEYS[1], tostring(new)) return new");
        script.setResultType(Long.class);
        return script;
    }

    @Bean("decrementScript")
    public DefaultRedisScript<Long> decrementScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText("local current = redis.call('GET', KEYS[1]) if not current then redis.call('SET', KEYS[1], '0') current = '0' end local new = tonumber(current) - 1 if new < 0 then new = 0 end redis.call('SET', KEYS[1], tostring(new)) return new");
        script.setResultType(Long.class);
        return script;
    }
}
