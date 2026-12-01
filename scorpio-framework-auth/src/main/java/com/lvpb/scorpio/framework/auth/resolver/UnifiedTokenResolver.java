package com.lvpb.scorpio.framework.auth.resolver;

import cn.hutool.core.util.StrUtil;
import org.jspecify.annotations.Nullable;

/**
 * 统一 token 解析器接口（17 号规格评审②新增——双 token 校验体系的分流点）
 *
 * <p>auth 定义接口 + 原生分支实现；oauth 注册 access-token/apikey 分支
 * （bean 收集——新增协议零改 auth 的 Filter）。</p>
 *
 * @author lvpb
 */
public interface UnifiedTokenResolver {

    /**
     * 是否支持解析该请求凭证（前缀匹配——Sa-Token token-prefix 能力）。
     *
     * @param tokenValue 请求携带的 token 值（可空）
     * @return true 表示本解析器处理
     */
    boolean supports(@Nullable String tokenValue);

    /**
     * 解析 token 为会话身份（校验 + 提取）。
     *
     * @param tokenValue token 值
     * @return 解析出的复合 loginId（身份五元组的锚）；无效 token 抛认证异常
     */
    String resolve(@Nullable String tokenValue);
}
