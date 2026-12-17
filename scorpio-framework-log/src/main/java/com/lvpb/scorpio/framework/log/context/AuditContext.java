package com.lvpb.scorpio.framework.log.context;

import com.lvpb.scorpio.framework.log.constant.LogConstants;
import org.jspecify.annotations.Nullable;

/**
 * 审计上下文（请求 attribute 形态）。无 Servlet / 无 spring-web 时全部方法空操作或返回 null，
 * 避免 Job/MQ 线程类加载失败。
 *
 * @author lvpb
 */
public final class AuditContext {

    /**
     * 快照持有体。
     */
    public static final class Snapshot {
        private String beforeData;
        private String afterData;
        private String diffData;
        private String operationContent;

        public @Nullable String beforeData() {
            return beforeData;
        }

        public @Nullable String afterData() {
            return afterData;
        }

        public @Nullable String diffData() {
            return diffData;
        }

        public @Nullable String operationContent() {
            return operationContent;
        }
    }

    private AuditContext() {
    }

    public static void setBeforeData(String before) {
        Snapshot s = snapshotOrNull();
        if (s != null) {
            s.beforeData = before;
        }
    }

    public static void setAfterData(String after) {
        Snapshot s = snapshotOrNull();
        if (s != null) {
            s.afterData = after;
        }
    }

    public static void setDiffData(String diff) {
        Snapshot s = snapshotOrNull();
        if (s != null) {
            s.diffData = diff;
        }
    }

    public static void setOperationContent(String content) {
        Snapshot s = snapshotOrNull();
        if (s != null) {
            s.operationContent = content;
        }
    }

    /**
     * @return 快照；无请求上下文返回 null
     */
    public static @Nullable Snapshot current() {
        Object request = currentRequestOrNull();
        if (request == null) {
            return null;
        }
        try {
            Object existing = request.getClass()
                    .getMethod("getAttribute", String.class)
                    .invoke(request, LogConstants.AUDIT_CONTEXT_ATTRIBUTE);
            return existing instanceof Snapshot snapshot ? snapshot : null;
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    private static @Nullable Snapshot snapshotOrNull() {
        Object request = currentRequestOrNull();
        if (request == null) {
            return null;
        }
        try {
            Object existing = request.getClass()
                    .getMethod("getAttribute", String.class)
                    .invoke(request, LogConstants.AUDIT_CONTEXT_ATTRIBUTE);
            if (existing instanceof Snapshot snapshot) {
                return snapshot;
            }
            Snapshot snapshot = new Snapshot();
            request.getClass()
                    .getMethod("setAttribute", String.class, Object.class)
                    .invoke(request, LogConstants.AUDIT_CONTEXT_ATTRIBUTE, snapshot);
            return snapshot;
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    private static @Nullable Object currentRequestOrNull() {
        try {
            Class<?> holder = Class.forName("org.springframework.web.context.request.RequestContextHolder");
            Object attrs = holder.getMethod("getRequestAttributes").invoke(null);
            if (attrs == null) {
                return null;
            }
            Class<?> servletAttrs = Class.forName(
                    "org.springframework.web.context.request.ServletRequestAttributes");
            if (!servletAttrs.isInstance(attrs)) {
                return null;
            }
            return servletAttrs.getMethod("getRequest").invoke(attrs);
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }
}
