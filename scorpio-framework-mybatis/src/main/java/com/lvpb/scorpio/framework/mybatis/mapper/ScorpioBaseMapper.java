package com.lvpb.scorpio.framework.mybatis.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import com.github.yulichang.base.MPJBaseMapper;
import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import com.lvpb.scorpio.framework.mybatis.util.PageConvert;
import org.jspecify.annotations.Nullable;

/**
 * Scorpio 统一 Mapper 基接口（14 号规格 Q-M07）
 *
 * <p>业务 Mapper 继承本接口一次即获得三层能力：</p>
 * <ol>
 *   <li><b>单表 CRUD</b>——{@code BaseMapper}（MP 原生）；</li>
 *   <li><b>连表 + 参数判空</b>——{@code MPJBaseMapper}（selectJoinList/
 *       selectJoinPage 与 xxIfExists 判空系列，Q-M02 引入 MPJ 的红利）；</li>
 *   <li><b>一键分页</b>——{@link #selectPage(PageRequest, Wrapper)}：分页 + 自动
 *       白名单安全排序 + 直出 core 协议层 {@link PageResult}，业务零负担。</li>
 * </ol>
 *
 * <p>连表分页走 {@code selectJoinPage}（返回 IPage），业务手转
 * {@link PageConvert#toResult}——薄封装，用得频繁再加便捷方法。</p>
 *
 * <p>实体 Class 经接口泛型反射解析（{@link ReflectionKit#getSuperClassGenericType}，
 * yudao 同款路径）：解析失败时排序全丢不阻断分页（排序属增强）。14 号校准点④——
 * JDK 动态代理下实测解析正确性。</p>
 *
 * @param <T> 实体类型
 * @author lvpb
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
