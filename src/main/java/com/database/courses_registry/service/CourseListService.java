package com.database.courses_registry.service;

import com.database.courses_registry.cache.CacheService;
import com.database.courses_registry.dto.CoursesPageResponse;
import io.micrometer.observation.annotation.Observed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class CourseListService {

    private final CacheService cacheService;

    @Observed(name = "getCoursesPaginated")
    public CoursesPageResponse getCoursesPaginated(int page, int size) {
        log.debug("Getting paginated courses - page: {}, size: {}", page, size);
        if (page < 0) {
            page = 0;
        }
        if (size <= 0 || size > 100) {
            size = 20;
        }

        return cacheService.getCoursesPaginated(page, size);
    }
}
