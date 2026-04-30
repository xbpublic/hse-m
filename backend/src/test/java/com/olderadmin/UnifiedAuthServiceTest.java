package com.olderadmin;

import com.olderadmin.service.UnifiedAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class UnifiedAuthServiceTest {

    @Autowired
    private UnifiedAuthService unifiedAuthService;

    @Test
    void contextLoads() {
        assertNotNull(unifiedAuthService);
    }
}
