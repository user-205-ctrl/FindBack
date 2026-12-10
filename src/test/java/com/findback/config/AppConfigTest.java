package com.findback.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AppConfigTest {
    @Test
    void exposesProjectIdentity() {
        assertEquals("FindBack", AppConfig.NAME);
        assertEquals("校园智能失物招领系统", AppConfig.CHINESE_NAME);
    }

    @Test
    void loadsBuildVersionFromResources() {
        assertFalse(AppConfig.VERSION.isBlank());
        assertFalse(AppConfig.VERSION.contains("${"));
    }
}
