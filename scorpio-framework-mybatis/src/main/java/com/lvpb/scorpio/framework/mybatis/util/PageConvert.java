package com.lvpb.scorpio.framework.mybatis.util;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lvpb.scorpio.framework.core.enums.SortDirection;
import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import com.lvpb.scorpio.framework.core.page.SortField;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 分页桥接
 *
 * <p>core 协议层分页对象（PageRequest/PageResult）↔ MP 执行层分页对象
 * （Page/IPage）的双向转换器——协议层字段干净（不带 MP 内部字段），业务层
 * 全程只用 core 契约。</p>
 *
 * <p><b>排序自动白名单</b>（核心设计）：ORDER BY 的列名无法参数化（SQL 语言
 * 特性），前端传入的排序字段是字符串拼接点——注入面。白名单取
 * {@link TableInfo}（实体编译期已映射字段）封闭集，非法字段直接丢弃
 * （core fail-closed 语义）；匹配口径为<b>实体属性名</b>（camelCase，前端模型
 * 与实体属性同构），转换时映射为数据库列名生成 {@link OrderItem}。</p>
 *
 * <p>无实体元数据（entityClass 为 null/TableInfo 未注册）时排序全丢——
 * 分页照常执行，排序属增强不阻断主流程。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageConvert {

    /**
     * 请求侧转换：PageRequest → MP Page（含安全排序）。
     *
     * @param request     分页请求（非 null；pageNum/pageSize 已含安全钳制）
     * @param entityClass 实体类（可 null——null 时排序全丢）
     * @param <T>         实体类型
     * @return MP 分页对象
     */
    public static <T> Page<T> toPage(@Nullable PageRequest request, @Nullable Class<T> entityClass) {
        PageRequest safeRequest = Optional.ofNullable(request).orElseGet(PageRequest::new);
        Page<T> page = new Page<>(safeRequest.getSafePageNum(), safeRequest.getSafePageSize());
        if (Objects.isNull(entityClass)) {
            return page;
        }
        TableInfo tableInfo = TableInfoHelper.getTableInfo(entityClass);
        if (Objects.isNull(tableInfo)) {
            return page;
        }
        // 白名单含主键属性。主键在 keyProperty，不在 fieldList，漏掉则按主键排序会被丢掉。
        List<TableFieldInfo> fieldList = tableInfo.getFieldList();
        java.util.Set<String> allowedFields = new java.util.HashSet<>();
        if (Objects.nonNull(tableInfo.getKeyProperty())) {
            allowedFields.add(tableInfo.getKeyProperty());
        }
        fieldList.forEach(field -> allowedFields.add(field.getProperty()));
        List<SortField> safeSorts = safeRequest.getSafeSorts(allowedFields);
        for (SortField sort : safeSorts) {
            // 主键通道：属性名 → keyColumn
            if (sort.getField().equals(tableInfo.getKeyProperty())) {
                page.addOrder(sort.getDirection() == SortDirection.DESC
                        ? OrderItem.desc(tableInfo.getKeyColumn())
                        : OrderItem.asc(tableInfo.getKeyColumn()));
                continue;
            }
            // 普通字段通道：属性名 → TableFieldInfo.column
            fieldList.stream()
                    .filter(field -> field.getProperty().equals(sort.getField()))
                    .findFirst()
                    .ifPresent(field -> page.addOrder(sort.getDirection() == SortDirection.DESC
                            ? OrderItem.desc(field.getColumn())
                            : OrderItem.asc(field.getColumn())));
        }
        return page;
    }

    /**
     * 响应侧转换：MP IPage → core PageResult（协议纯净，不带 MP 内部字段）。
     *
     * @param page MP 分页结果（可 null——null 时返回空结果）
     * @param <T>  记录类型
     * @return 协议层分页结果
     */
    public static <T> PageResult<T> toResult(@Nullable IPage<T> page) {
        if (Objects.isNull(page)) {
            PageRequest fallback = new PageRequest();
            return PageResult.empty(fallback.getSafePageNum(), fallback.getSafePageSize());
        }
        return PageResult.of(page.getCurrent(), page.getSize(), page.getTotal(), page.getRecords());
    }
}
