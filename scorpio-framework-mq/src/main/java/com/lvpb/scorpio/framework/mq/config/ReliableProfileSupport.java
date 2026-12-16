package com.lvpb.scorpio.framework.mq.config;

import org.springframework.core.env.Environment;

/**
 * 可靠档判定：profile=reliable，或 outbox.enabled=true。
 *
 * @author lvpb
 */
final class ReliableProfileSupport {

    private ReliableProfileSupport() {
    }

    static boolean reliable(Environment environment) {
        String profile = environment.getProperty("scorpio.mq.profile", "local");
        boolean alias = environment.getProperty("scorpio.mq.outbox.enabled", Boolean.class, false);
        return "reliable".equalsIgnoreCase(profile) || alias;
    }
}
