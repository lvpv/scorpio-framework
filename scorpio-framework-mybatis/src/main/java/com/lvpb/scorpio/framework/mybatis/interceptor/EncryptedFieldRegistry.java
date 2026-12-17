package com.lvpb.scorpio.framework.mybatis.interceptor;

import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lvpb.scorpio.framework.mybatis.annotation.EncryptedField;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.session.Configuration;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link EncryptedField} 字段注册表。拦截器按类型取字段；{@link #allEncryptedFields()} 列出已注册的加密列。
 *
 * <p>扫描类及其父类，只接受 String，否则失败。列名优先用 MyBatis-Plus 的 TableInfo，没有则用属性名。
 * {@link #seedFrom(Configuration)} 在启动时预热；未预热前全量查询只反映已经访问过的类型。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class EncryptedFieldRegistry {

    /**
     * 扫描缓存（类 → 加密字段集；负缓存——无注解类空集同样入册，热路径零重复反射）
     */
    private final ConcurrentHashMap<Class<?>, List<EncryptedFieldMeta>> cache = new ConcurrentHashMap<>();

    /**
     * 该类型的加密字段（缓存命中或现场扫描）。
     *
     * @param type 实体类型（任意类型安全——无注解返回空集并负缓存）
     * @return 字段元数据集（不可变——空集表示无加密字段）
     */
    public List<EncryptedFieldMeta> fieldsOf(Class<?> type) {
        if (Objects.isNull(type)) {
            return List.of();
        }
        return cache.computeIfAbsent(type, this::scan);
    }

    /**
     * 该类型是否有加密字段（拦截器快速路径）。
     *
     * @param type 类型
     * @return true 有
     */
    public boolean hasEncryptedFields(Class<?> type) {
        return !fieldsOf(type).isEmpty();
    }

    /**
     * 是否已经注册过任何加密字段。启动预热之前，只反映已经访问过的类型。
     *
     * @return true 有
     */
    public boolean hasAnyEncryptedFields() {
        return cache.values().stream().anyMatch(metas -> !metas.isEmpty());
    }

    /**
     * 已注册的全部加密字段，供按表列生成迁移。
     *
     * @return 字段元数据，按注册顺序
     */
    public List<EncryptedFieldMeta> allEncryptedFields() {
        List<EncryptedFieldMeta> all = new ArrayList<>();
        cache.values().forEach(all::addAll);
        return all;
    }

    /**
     * 从 MyBatis Configuration 预热（启动期一次——遍历全部 MappedStatement
     * 的参数类型与结果类型注册入册）。
     *
     * @param configuration MyBatis 配置（SqlSessionFactory 取）
     */
    public void seedFrom(Configuration configuration) {
        for (Object statement : configuration.getMappedStatements()) {
            if (!(statement instanceof MappedStatement mappedStatement)) {
                continue;
            }
            // 参数类型可空（MyBatis 未指定 parameterType 时为 null——如纯 Wrapper 查询）
            Class<?> parameterType = mappedStatement.getParameterMap().getType();
            if (Objects.nonNull(parameterType)) {
                fieldsOf(parameterType);
            }
            for (ResultMap resultMap : mappedStatement.getResultMaps()) {
                if (Objects.nonNull(resultMap.getType())) {
                    fieldsOf(resultMap.getType());
                }
            }
        }
    }

    /**
     * 扫描类与父类链 @EncryptedField 字段（非 String 抛错；列名 TableInfo 感知）。
     * @param type 实体类型
     * @return 字段元数据集
     */
    private List<EncryptedFieldMeta> scan(Class<?> type) {
        List<EncryptedFieldMeta> metas = new ArrayList<>();
        for (Class<?> current = type; Objects.nonNull(current) && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (!field.isAnnotationPresent(EncryptedField.class) || isStaticOrTransient(field)) {
                    continue;
                }
                if (field.getType() != String.class) {
                    throw new IllegalArgumentException("@EncryptedField 仅支持 String 字段: "
                            + type.getName() + "." + field.getName() + "（实际 " + field.getType().getName() + "）");
                }
                field.setAccessible(true);
                metas.add(new EncryptedFieldMeta(
                        tableName(type),
                        columnName(type, field.getName()),
                        field.getName(),
                        field));
            }
        }
        return List.copyOf(metas);
    }

    /**
     * 静态/瞬态字段过滤（不参与加密）。
     * @param field 字段
     * @return true 跳过
     */
    private boolean isStaticOrTransient(Field field) {
        int modifiers = field.getModifiers();
        return Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers);
    }

    /**
     * 表名解析（MP TableInfo；无映射退化类简名）。
     * @param type 实体类型
     * @return 表名
     */
    private String tableName(Class<?> type) {
        TableInfo tableInfo = TableInfoHelper.getTableInfo(type);
        return Objects.isNull(tableInfo) ? type.getSimpleName() : tableInfo.getTableName();
    }

    /**
     * 列名解析（@TableField 映射感知；无 TableInfo 退化属性名）。
     * @param type 实体类型
     * @param propertyName 属性名
     * @return 列名
     */
    private String columnName(Class<?> type, String propertyName) {
        TableInfo tableInfo = TableInfoHelper.getTableInfo(type);
        if (Objects.isNull(tableInfo)) {
            return propertyName;
        }
        for (TableFieldInfo fieldInfo : tableInfo.getFieldList()) {
            if (fieldInfo.getProperty().equals(propertyName)) {
                return fieldInfo.getColumn();
            }
        }
        return propertyName;
    }

    /**
     * 加密字段元数据（迁移枚举 + 拦截读写共用）
     *
     * @param table    所属表（MP TableInfo；无映射退化类名）
     * @param column   列名（@TableField 映射感知；无 TableInfo 退化属性名）
     * @param property 属性名
     * @param field    反射字段（已 setAccessible——热路径直读写）
     */
    public record EncryptedFieldMeta(
            String table,
            String column,
            String property,
            Field field) {

        /**
         * 列迁移描述（迁移 SQL/报告用）。
         *
         * @return {table}.{column}（属性 {property}）
         */
        public String describe() {
            return table + "." + column + "（属性 " + property + "）";
        }
    }
}
