package com.lvpb.scorpio.framework.mq.config;

import org.springframework.core.env.Environment;

/**
 * 可靠档判定：只认 {@code scorpio.mq.profile=reliable}。
 *
 * @author lvpb
 * @since 2026-12-16
 */
final class ReliableProfileSupport {

    private ReliableProfileSupport() {
    }

    static boolean reliable(Environment environment) {
        String profile = environment.getProperty("scorpio.mq.profile", "local");
        return "reliable".equalsIgnoreCase(profile);
    }
}
