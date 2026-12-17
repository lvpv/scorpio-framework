package com.lvpb.scorpio.framework.log.context;

import com.lvpb.scorpio.framework.log.constant.LogConstants;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 审计上下文（请求 attribute 形态）。无 Servlet / 无 spring-web 时全部方法空操作或返回 null，
 * 避免 Job/MQ 线程类加载失败。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class AuditContext {

    /**
     * 快照持有体。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    public static final class Snapshot {
        private String beforeData;
        private String afterData;
        private String diffData;
        private String operationContent;

        /**
         * 返回之前数据。
         *
         * @return 文本
         */
        public @Nullable String beforeData() {
            return beforeData;
        }

        /**
         * 返回之后数据。
         *
         * @return 文本
         */
        public @Nullable String afterData() {
            return afterData;
        }

        /**
         * 返回差异数据。
         *
         * @return 文本
         */
        public @Nullable String diffData() {
            return diffData;
        }

        /**
         * 返回操作内容。
         *
         * @return 文本
         */
        public @Nullable String operationContent() {
            return operationContent;
        }
    }

    private AuditContext() {
    }

    /**
     * 设置之前数据。
     *
     * @param before 之前
     */
    public static void setBeforeData(String before) {
        Snapshot s = snapshotOrNull();
        if (Objects.nonNull(s)) {
            s.beforeData = before;
        }
    }

    /**
     * 设置之后数据。
     *
     * @param after 之后
     */
    public static void setAfterData(String after) {
        Snapshot s = snapshotOrNull();
        if (Objects.nonNull(s)) {
            s.afterData = after;
        }
    }

    /**
     * 设置差异数据。
     *
     * @param diff 差异
     */
    public static void setDiffData(String diff) {
        Snapshot s = snapshotOrNull();
        if (Objects.nonNull(s)) {
            s.diffData = diff;
        }
    }

    /**
     * 设置操作内容。
     *
     * @param content 内容
     */
    public static void setOperationContent(String content) {
        Snapshot s = snapshotOrNull();
        if (Objects.nonNull(s)) {
            s.operationContent = content;
        }
    }

    /**
     * @return 快照；无请求上下文返回 null
     */
    public static @Nullable Snapshot current() {
        Object request = currentRequestOrNull();
        if (Objects.isNull(request)) {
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
        if (Objects.isNull(request)) {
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
            if (Objects.isNull(attrs)) {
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
