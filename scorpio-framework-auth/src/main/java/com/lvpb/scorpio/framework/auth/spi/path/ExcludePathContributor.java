package com.lvpb.scorpio.framework.auth.spi.path;

import java.util.List;

/**
 * 鉴权排除路径贡献者（open ——白名单第四级"框架模块贡献"）
 *
 * <p><b>形态</b>：auth 装配合并白名单时收集全部实现 Bean 的贡献路径（第四级
 * 内置 + 文档 + 业务配置之后）。语义契约：<b>进白名单只免登录校验，不免防线</b>
 * ——贡献方（如 open）必须自带完整防线链（签名/防重放/身份），否则该路径
 * 即裸奔（policy 白名单优先序同款纪律）。</p>
 *
 * <p><b>可让渡协作点</b>：框架模块实现贡献（open 的 @OpenApi 收集）；业务
 * 也可 Bean 覆盖扩展。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@FunctionalInterface
public interface ExcludePathContributor {

    /**
     * 贡献的排除路径（Ant 风格——并入 sa-token 校验白名单）。
     *
     * @return 路径列表（空=无贡献）
     */
    List<String> excludePaths();
}
