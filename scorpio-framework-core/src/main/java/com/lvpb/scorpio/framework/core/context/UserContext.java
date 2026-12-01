package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Set;

/**
 * 用户上下文（ThreadLocal 会话快照，读公开/写控制三层）
 *
 * <p><b>读取时机</b>：非"登录时写一次"——登录写的是 Redis 会话；
 * <b>每请求由 auth 的 LoginInterceptor 从会话还原快照写入</b>
 * （preHandle 写 / afterCompletion 清）；JOB 由执行器写执行身份；
 * MQ 由消费者恢复；异步由 {@link ContextSnapshot#open()} 恢复。</p>
 *
 * <p><b>写控制三层防篡改</b>：</p>
 * <ol>
 *   <li>{@code set()/clear()} 标注 {@link FrameworkInternal}——业务代码调用被
 *       ArchUnit 规则阻断（白名单：auth/job/mq/桥接）</li>
 *   <li>{@link Writer} 绑定仅一次（core 装配期，重复绑定/多模块声明 → 启动失败）</li>
 *   <li>core 包内部仅 context 包允许触达 ThreadLocal 原子写（doWrite/doClear 包私有）</li>
 * </ol>
 *
 * @author lvpb
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UserContext {

    /**
     * 用户快照持有器
     */
    private static final ThreadLocal<UserInfo> USER_HOLDER = new ThreadLocal<>();

    /**
     * 已绑定的 Writer（防篡改：绑定记录，重复绑定即启动失败）
     */
    private static volatile Writer boundWriter;

    /**
     * 标准线程级 Writer 实现（ThreadLocal 直写）
     */
    private static final Writer THREAD_LOCAL_WRITER = new ThreadLocalWriter();

    /**
     * 上下文写入器契约：由需要"声明会话写入权"的模块（auth 等）实现并注册为 Bean，
     * core 装配期查容器绑定唯一实现。
     *
     * <p>接口本身 public（Spring Bean 类型匹配需要），但绑定受控：
     * 容器中出现多于一个实现 → 启动失败；零个 → 上下文只读空状态。</p>
     */
    public interface Writer {

        /**
         * 写入用户快照（preHandle / 任务开始 / 消费开始）。
         *
         * @param userInfo 用户快照；null 等同清除
         */
        void write(@Nullable UserInfo userInfo);

        /**
         * 清除用户快照（afterCompletion / 任务结束 / 消费结束）。
         */
        void clear();
    }

    /**
     * 标准线程级 Writer 实现：直写 ThreadLocal。
     */
    private static final class ThreadLocalWriter implements Writer {

        @Override
        public void write(@Nullable UserInfo userInfo) {
            doWrite(userInfo);
        }

        @Override
        public void clear() {
            doClear();
        }
    }

    // ==================== 读 API（全公开，null 安全） ====================
    // 热路径：每请求高频调用（UserContext 读 API），保留原始 == null 判空避免包装调用开销

    /**
     * 当前用户快照；未写入时 null。
     *
     * @return 用户快照或 null
     */
    public static @Nullable UserInfo getUser() {
        return USER_HOLDER.get();
    }

    /**
     * 当前用户 ID；未登录/未写入时 null。
     *
     * @return 用户 ID 或 null
     */
    public static @Nullable Long getUserId() {
        UserInfo user = getUser();
        return user == null ? null : user.getUserId();
    }

    /**
     * 当前登录名；未写入时 null。
     *
     * @return username 或 null
     */
    public static @Nullable String getUsername() {
        UserInfo user = getUser();
        return user == null ? null : user.getUsername();
    }

    /**
     * 当前租户 ID；未写入时 null。
     *
     * @return 租户 ID 或 null
     */
    public static @Nullable Long getTenantId() {
        UserInfo user = getUser();
        return user == null ? null : user.getTenantId();
    }

    /**
     * 当前角色 ID 集合；未写入时 null。
     *
     * @return roleIds 或 null
     */
    public static @Nullable Set<Long> getRoleIds() {
        UserInfo user = getUser();
        return user == null ? null : user.getRoleIds();
    }

    /**
     * 当前角色标识集合；未写入时 null。
     *
     * @return roleKeys 或 null
     */
    public static @Nullable Set<String> getRoleKeys() {
        UserInfo user = getUser();
        return user == null ? null : user.getRoleKeys();
    }

    /**
     * 当前权限标识集合；未写入时 null。
     *
     * @return permissions 或 null
     */
    public static @Nullable Set<String> getPermissions() {
        UserInfo user = getUser();
        return user == null ? null : user.getPermissions();
    }

    /**
     * 当前组织 ID 集合；未写入时 null。
     *
     * @return orgIds 或 null
     */
    public static @Nullable Set<Long> getOrgIds() {
        UserInfo user = getUser();
        return user == null ? null : user.getOrgIds();
    }

    /**
     * 主组织 ID；未写入时 null。
     *
     * @return mainOrgId 或 null
     */
    public static @Nullable Long getMainOrgId() {
        UserInfo user = getUser();
        return user == null ? null : user.getMainOrgId();
    }

    /**
     * 当前生效组织 ID；未写入时 null。
     *
     * @return activeOrgId 或 null
     */
    public static @Nullable Long getActiveOrgId() {
        UserInfo user = getUser();
        return user == null ? null : user.getActiveOrgId();
    }

    /**
     * 当前用户是否超级管理员；未写入时 false。
     *
     * @return 超管返回 true
     */
    public static boolean isAdmin() {
        UserInfo user = getUser();
        return user != null && user.isAdmin();
    }

    /**
     * 断言超管身份；非超管抛 ACCESS_DENIED（未写入视为非超管）。
     */
    public static void assertAdmin() {
        UserInfo user = getUser();
        if (user == null) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED);
        }
        user.assertAdmin();
    }

    /**
     * 是否持有指定权限；未写入时 false。
     *
     * @param permission 权限标识
     * @return 持有返回 true
     */
    public static boolean hasPermission(String permission) {
        UserInfo user = getUser();
        return user != null && user.hasPermission(permission);
    }

    /**
     * 是否持有任一权限；未写入时 false。
     *
     * @param permissions 权限标识集合
     * @return 持有任一返回 true
     */
    public static boolean hasAnyPermission(String... permissions) {
        UserInfo user = getUser();
        return user != null && user.hasAnyPermission(permissions);
    }

    // ==================== 写 API（@FrameworkInternal，白名单外调用被 ArchUnit 阻断） ====================

    /**
     * 写入用户快照（框架内部：auth LoginInterceptor / job 执行器 / mq 消费者 /
     * ContextSnapshot 恢复）。
     *
     * @param userInfo 用户快照；null 等同清除
     */
    @FrameworkInternal("仅 auth/job/mq 等框架模块与 core 桥接调用，业务代码禁止写入")
    public static void set(@Nullable UserInfo userInfo) {
        doWrite(userInfo);
    }

    /**
     * 清除用户快照（框架内部：请求出口/执行边界收尾）。
     */
    @FrameworkInternal("仅 auth/job/mq 等框架模块与 core 桥接调用，业务代码禁止清除")
    public static void clear() {
        doClear();
    }

    // ==================== Writer 绑定（core 装配期，仅一次） ====================

    /**
     * 标准线程级 Writer 实现（供测试与后续模块桥接复用）。
     *
     * @return ThreadLocal 直写实现
     */
    public static Writer threadLocalWriter() {
        return THREAD_LOCAL_WRITER;
    }

    /**
     * 绑定 Writer（core 装配期调用一次）：容器中唯一实现者获得会话写入权。
     *
     * <p>重复绑定视为多模块抢写，直接抛 IllegalStateException 终止启动。</p>
     *
     * @param writer 待绑定的写入器
     */
    @FrameworkInternal("仅 core 装配类 ScorpioCoreAutoConfiguration 启动期调用一次")
    public static void bindWriter(@NonNull Writer writer) {
        Objects.requireNonNull(writer, "writer 不能为空");
        synchronized (UserContext.class) {
            if (boundWriter != null) {
                throw new IllegalStateException("UserContext Writer 已绑定，禁止多模块抢写");
            }
            boundWriter = writer;
        }
    }

    /**
     * Writer 是否已绑定（装配自知/测试用）。
     *
     * @return 已绑定返回 true
     */
    public static boolean isWriterBound() {
        return boundWriter != null;
    }

    /**
     * 写入快照（包私有原子操作，仅供本包 Writer 实现/ContextScope 恢复使用）。
     */
    static void doWrite(UserInfo userInfo) {
        if (userInfo == null) {
            doClear();
            return;
        }
        USER_HOLDER.set(userInfo);
    }

    /**
     * 清除快照（包私有原子操作）。
     */
    static void doClear() {
        USER_HOLDER.remove();
    }
}
