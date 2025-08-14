package com.database.courses_registry.controller;

import com.database.courses_registry.cache.CacheService;
import com.database.courses_registry.service.slot.CourseSlotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/cache")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Cache Management", description = "API quản lý cache - Cache Management API")
public class CacheManagementController {

    private final RedisTemplate<String, Object> redisTemplate;
    private final CacheService cacheService;
    private final CourseSlotService courseSlotService;

    @PostMapping("/clear")
    @Operation(
        summary = "Clear tất cả cache", 
        description = "Xóa toàn bộ cache trong Redis và application cache"
    )
    public ResponseEntity<Map<String, Object>> clearAllCache() {
        try {
            log.info("Starting cache clear operation");
            
    
            redisTemplate.getConnectionFactory().getConnection().flushAll();
            
            cacheService.clearAllCache();
            
            log.info("Cache cleared successfully");
            
            return ResponseEntity.ok(Map.of(
                "status", "SUCCESS",
                "message", "All cache cleared successfully",
                "timestamp", System.currentTimeMillis(),
                "redisCleared", true,
                "applicationCacheCleared", true
            ));
            
        } catch (Exception e) {
            log.error("Failed to clear cache: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "ERROR",
                "message", "Failed to clear cache: " + e.getMessage(),
                "timestamp", System.currentTimeMillis()
            ));
        }
    }
}