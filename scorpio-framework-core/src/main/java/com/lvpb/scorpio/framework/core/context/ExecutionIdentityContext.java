package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 执行身份上下文（ExecutionIdentity ThreadLocal）
 *
 * <p>auth 模块在认证成功后写入并桥接 UserContext；job/mcp/openapi 入口
 * 各自写入对应主体身份。异步/子线程经 {@link ContextSnapshot#open()} 恢复。</p>
 *
 * @author lvpb
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExecutionIdentityContext {

    /**
     * 执行身份持有器
     */
    private static final ThreadLocal<ExecutionIdentity> HOLDER = new ThreadLocal<>();

    /**
     * 当前执行身份；未写入时 null。
     *
     * @return ExecutionIdentity 或 null
     */
    public static @Nullable ExecutionIdentity getIdentity() {
        return HOLDER.get();
    }

    /**
     * 当前主体类型；未写入时 null。
     * <p>热路径：每请求高频读，保留原始判空避免包装调用开销。</p>
     *
     * @return ActorType 或 null
     */
    public static @Nullable ActorType getActorType() {
        ExecutionIdentity identity = HOLDER.get();
        return identity == null ? null : identity.getActorType();
    }

    /**
     * 写入执行身份（框架内部：auth 认证成功 / job 执行器 / mcp / openapi 入口）。
     *
     * @param identity 执行身份；null 等同清除
     */
    @FrameworkInternal("仅 auth/job/mcp/openapi 等框架模块入口调用")
    public static void set(@Nullable ExecutionIdentity identity) {
        doWrite(identity);
    }

    /**
     * 清除执行身份（框架内部：请求出口/执行边界收尾）。
     */
    @FrameworkInternal("仅 auth/job/mcp/openapi 等框架模块收尾调用")
    public static void clear() {
        doClear();
    }

    /**
     * 写入（包私有原子操作，供 ContextScope 恢复用）。
     */
    static void doWrite(ExecutionIdentity identity) {
        if (identity == null) {
            doClear();
            return;
        }
        HOLDER.set(identity);
    }

    /**
     * 清除（包私有原子操作）。
     */
    static void doClear() {
        HOLDER.remove();
    }
}
