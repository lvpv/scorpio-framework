package com.lvpb.scorpio.framework.mybatis.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import com.github.yulichang.base.MPJBaseMapper;
import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import com.lvpb.scorpio.framework.mybatis.util.PageConvert;
import org.jspecify.annotations.Nullable;

/**
 * Scorpio 统一 Mapper 基接口
 *
 * <p>业务 Mapper 继承本接口一次即获得三层能力：</p>
 * <ol>
 *   <li><b>单表 CRUD</b>——{@code BaseMapper}（MP 原生）；</li>
 *   <li><b>连表查询</b>——{@code MPJBaseMapper} 的 selectJoinList、selectJoinPage，以及参数为空时跳过条件的方法；</li>
 *   <li><b>分页</b>——{@link #selectPage(PageRequest, Wrapper)}：带排序白名单，直接返回 {@link PageResult}。</li>
 * </ol>
 *
 * <p>连表分页使用 {@code selectJoinPage}，再经 {@link PageConvert#toResult} 转成 {@link PageResult}。</p>
 *
 * <p>实体类从接口泛型解析。解析失败时不做排序，分页照常返回。</p>
 *
 * @param <T> 实体类型
 * @author lvpb
 * @since 2026-11-27
 */
public interface ScorpioBaseMapper<T> extends MPJBaseMapper<T> {

    /**
     * 一键分页：分页参数 + 安全排序 + core 协议结果。
     *
     * @param request 分页请求（可 null——null 时默认分页参数）
     * @param wrapper 查询条件（可 null——null 时无条件）
     * @return 分页结果（list 永不为 null，core 契约）
     */
    default PageResult<T> selectPage(@Nullable PageRequest request, @Nullable Wrapper<T> wrapper) {
        return PageConvert.toResult(selectPage(PageConvert.toPage(request, resolveEntityClass()), wrapper));
    }

    /**
     * 解析实体 Class：从 mapper 接口的泛型声明（{@code XxxMapper extends
     * ScorpioBaseMapper<Order>}）提取——JDK 动态代理类经接口链解析。
     *
     * @return 实体 Class；解析失败返回 null（排序全丢，分页照常）
     */
    @Nullable
    @SuppressWarnings("unchecked")
    default Class<T> resolveEntityClass() {
        try {
            return (Class<T>) ReflectionKit.getSuperClassGenericType(this.getClass(), ScorpioBaseMapper.class, 0);
        } catch (Exception e) {
            return null;
        }
    }
}
