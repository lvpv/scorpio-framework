package com.lvpb.scorpio.framework.auth.resolver;

import cn.dev33.satoken.stp.StpUtil;
import org.jspecify.annotations.Nullable;

/**
 * 原生 token 解析分支（17 号规格——auth 内置）
 *
 * <p>Sa-Token 原生 token（无前缀或原生前缀）→ StpUtil 校验 → 复合 loginId。
 * oauth 引入后其 access-token 分支（前缀 Bearer）与本分支并存分流。</p>
 *
 * @author lvpb
 */
public class NativeTokenResolver implements UnifiedTokenResolver {

    /**
     * 原生 token 不带 Bearer 前缀（Sa-Token 默认 token-style 无前缀；
     * 若业务配置了 token-prefix，原生前缀以外的都归本分支兜底处理）。
     *
     * @param tokenValue token 值
     * @return true 表示支持（默认兜底分支——oauth 分支先注册先匹配）
     */
    @Override
    public boolean supports(@Nullable String tokenValue) {
        return true;
    }

    /**
     * StpUtil 校验 + 提取复合 loginId。
     *
     * @param tokenValue token 值
     * @return 复合 loginId；无效抛 NotLoginException（Sa-Token 原生异常，
     *         由 auth 异常映射转 core 401 码）
     */
    @Override
    public String resolve(@Nullable String tokenValue) {
        StpUtil.checkLogin();
        return String.valueOf(StpUtil.getLoginId());
    }
}
