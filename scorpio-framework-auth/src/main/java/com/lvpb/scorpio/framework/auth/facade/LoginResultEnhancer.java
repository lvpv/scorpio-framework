package com.lvpb.scorpio.framework.auth.facade;

import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 登录结果增强器 SPI（17 号规格 Q-A04③ v1.2，2026-11-01 用户裁决回填）
 *
 * <p><b>职责</b>：登录成功后由门面回调——业务返回任意对象写入
 * {@link LoginResult#payload()}（昵称/头像/部门/菜单版本号等登录期一次性信息）。
 * 框架收集全部 Bean（可选注册，零 Bean 时 payload 为 null 不进协议）。</p>
 *
 * <p><b>与 Controller 自组装的关系（双通道）</b>：</p>
 * <ul>
 *   <li><b>enhancer 通道</b>：登录协议标准化（多端统一）+ 业务零拼装——
 *       推荐用于"每个登录响应都该带的用户信息"；</li>
 *   <li><b>Controller 自组装</b>：业务封装登录端点时自行查库拼装响应——
 *       适合端点差异化信息（不同设备返回不同结构）。</li>
 * </ul>
 *
 * <p><b>热路径提示</b>：回调在登录链路内同步执行（非预载），enhancer 内
 * 查库建议业务侧自缓存或仅查最小集。</p>
 *
 * @author lvpb
 */
public interface LoginResultEnhancer {

    /**
     * 构造登录扩展载荷。
     *
     * @param user    认证出的用户（非 null）
     * @param command 登录命令（grantType/ip/device 等上下文可用）
     * @return 载荷对象（null 表示本次无扩展——payload 不写入）
     */
    @Nullable
    Object createPayload(@NonNull AuthUser user, @NonNull LoginCommand command);
}
