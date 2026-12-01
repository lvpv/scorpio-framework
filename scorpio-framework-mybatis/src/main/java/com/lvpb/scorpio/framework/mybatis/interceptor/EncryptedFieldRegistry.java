package com.lvpb.scorpio.framework.mybatis.interceptor;

import cn.hutool.core.util.ObjectUtil;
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
import java.util.concurrent.ConcurrentHashMap;

/**
 * 加密字段注册表（23 号 Q4——拦截缓存 + 迁移枚举源）
 *
 * <p><b>双职责</b>：</p>
 * <ul>
 *   <li><b>拦截缓存</b>：类 → 加密字段集（懒扫描 + 负缓存——无注解类也缓存，
 *   热路径零重复反射）</li>
 *   <li><b>迁移枚举源</b>：启动期经 {@link #seedFrom(Configuration)} 遍历
 *   MappedStatement 预热全量注册——业务迁移"扫表从注册表来"（Q4 裁决：
 *   声明式跟随防漏表——加注解即入册，无需另维护表清单）</li>
 * </ul>
 *
 * <p><b>扫描纪律</b>：类 + 父类链全扫（BaseEntity 继承体系）；字段必须 String
 * （非 String 即 IllegalArgumentException fail-fast——契约前置暴露）；
 * 列名优先取 MP TableInfo（@TableField 映射感知），无 TableInfo 退化属性名。</p>
 *
 * <p>线程安全（ConcurrentHashMap.computeIfAbsent——扫描幂等）。</p>
 *
 * @author lvpb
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
        if (ObjectUtil.isNull(type)) {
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
     * 全库是否声明过任何加密字段（S-Fail 断言 + 迁移前置检查——
     * 启动期 seed 后调用方有效）。
     *
     * @return true 有
     */
    public boolean hasAnyEncryptedFields() {
        return cache.values().stream().anyMatch(metas -> !metas.isEmpty());
    }

    /**
     * 迁移枚举源：全部已注册加密字段（表/列/属性——Q4 裁决"扫表从注册表来"）。
     *
     * @return 字段元数据集（按注册序——业务据此逐表生成迁移 SQL）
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
            if (ObjectUtil.isNotNull(parameterType)) {
                fieldsOf(parameterType);
            }
            for (ResultMap resultMap : mappedStatement.getResultMaps()) {
                if (ObjectUtil.isNotNull(resultMap.getType())) {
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
        for (Class<?> current = type; ObjectUtil.isNotNull(current) && current != Object.class; current = current.getSuperclass()) {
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
        return ObjectUtil.isNull(tableInfo) ? type.getSimpleName() : tableInfo.getTableName();
    }

    /**
     * 列名解析（@TableField 映射感知；无 TableInfo 退化属性名）。
     * @param type 实体类型
     * @param propertyName 属性名
     * @return 列名
     */
    private String columnName(Class<?> type, String propertyName) {
        TableInfo tableInfo = TableInfoHelper.getTableInfo(type);
        if (ObjectUtil.isNull(tableInfo)) {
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
