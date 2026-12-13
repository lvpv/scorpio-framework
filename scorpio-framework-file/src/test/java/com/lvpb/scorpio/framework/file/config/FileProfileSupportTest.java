package com.lvpb.scorpio.framework.file.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * profile 解析与旧键拒绝。
 *
 * @author lvpb
 * @since 2026-12-13
 */
class FileProfileSupportTest {

    @Test
    void rejectLegacySimpleMode() {
        Environment env = envWith("scorpio.file.simple-mode", "true");
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> FileProfileSupport.rejectLegacyKeys(env));
        assertEquals(FileReason.FILE_LEGACY_KEY_FORBIDDEN, ex.getReason());
    }

    @Test
    void blankProfileWithStores_fails() {
        ScorpioFileProperties properties = new ScorpioFileProperties();
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> FileProfileSupport.resolveAndApply(properties, true));
        assertEquals(FileReason.FILE_PROFILE_MISCONFIGURED, ex.getReason());
    }

    @Test
    void blankProfileNoStores_becomesPath() {
        ScorpioFileProperties properties = new ScorpioFileProperties();
        properties.setDomain("http://127.0.0.1:8080");
        String profile = FileProfileSupport.resolveAndApply(properties, false);
        assertEquals(ScorpioFileProperties.PROFILE_PATH, profile);
        assertEquals(false, properties.isGovernance());
    }

    @Test
    void pathWithGovernance_fails() {
        ScorpioFileProperties properties = new ScorpioFileProperties();
        properties.setProfile("path");
        properties.setGovernance(true);
        properties.setDomain("http://127.0.0.1:8080");
        FrameworkException ex = assertThrows(FrameworkException.class,
                () -> FileProfileSupport.resolveAndApply(properties, false));
        assertEquals(FileReason.FILE_PROFILE_MISCONFIGURED, ex.getReason());
    }

    private static Environment envWith(String key, String value) {
        StandardEnvironment env = new StandardEnvironment();
        Map<String, Object> map = new HashMap<>();
        map.put(key, value);
        env.getPropertySources().addFirst(new MapPropertySource("test", map));
        return env;
    }
}
