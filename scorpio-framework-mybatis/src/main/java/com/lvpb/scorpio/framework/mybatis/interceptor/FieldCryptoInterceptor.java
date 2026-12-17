package com.lvpb.scorpio.framework.mybatis.interceptor;

import com.lvpb.scorpio.framework.core.contract.TextEncryptor;
import com.lvpb.scorpio.framework.mybatis.interceptor.EncryptedFieldRegistry.EncryptedFieldMeta;
import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.executor.resultset.ResultSetHandler;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.plugin.Signature;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 按 {@link EncryptedField} 在写库前加密、读库后解密。
 *
 * <p>写路径临时把字段换成密文，{@code setParameters} 结束后还原明文，业务对象不残留密文。
 * 读路径只处理实体行，不处理 Map。没有 {@link TextEncryptor} 时原样放行；
 * 已声明加密字段却没有实现时，由自动装配拒绝启动。</p>
 *
 * <p>同一对象在一次参数图里只处理一次。MyBatis 可能用多个键指向同一实体，重复加密会把密文再加密。
 * Wrapper 条件值不加密，加密列不能做等值查询。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Intercepts({
        @Signature(type = ParameterHandler.class, method = "setParameters", args = {PreparedStatement.class}),
        @Signature(type = ResultSetHandler.class, method = "handleResultSets", args = {Statement.class})
})
public class FieldCryptoInterceptor implements Interceptor {

    /**
     * 对象图遍历深度护栏（参数 Map 嵌套——防业务构造循环引用无限递归）
     */
    private static final int MAX_GRAPH_DEPTH = 5;

    /** 加密字段注册表 */
    private final EncryptedFieldRegistry registry;

    /** 加密器；没有实现时写读都原样放行 */
    private final @Nullable TextEncryptor encryptor;

    /**
     * 构造注入。
     *
     * @param registry  加密字段注册表
     * @param encryptor 加密器（可空——无实现时透传；有字段无实现由启动断言拦截）
     */
    public FieldCryptoInterceptor(EncryptedFieldRegistry registry, @Nullable TextEncryptor encryptor) {
        this.registry = registry;
        this.encryptor = encryptor;
    }

    /**
     * 拦截分发（ParameterHandler 走写路径/ResultSetHandler 走读路径/其余透传）。
     * @param invocation 调用上下文
     * @return 委托结果
     */
    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        Object target = invocation.getTarget();
        if (target instanceof ParameterHandler) {
            return interceptWrite(invocation, (ParameterHandler) target);
        }
        if (target instanceof ResultSetHandler) {
            return interceptRead(invocation);
        }
        return invocation.proceed();
    }

    /**
     * 插件包装（仅 ParameterHandler/ResultSetHandler 接管——其余原样）。
     * @param target 目标对象
     * @return 包装后对象
     */
    @Override
    public Object plugin(Object target) {
        return (target instanceof ParameterHandler || target instanceof ResultSetHandler)
                ? Plugin.wrap(target, this)
                : target;
    }

    /**
     * 写路径：加密 → 委托 → finally 还原明文（业务对象全程持明文）。
     * @param invocation 调用上下文
     * @param handler 参数处理器
     * @return 委托结果
     */
    private Object interceptWrite(Invocation invocation, ParameterHandler handler) throws Throwable {
        Object parameter = handler.getParameterObject();
        if (Objects.isNull(encryptor) || Objects.isNull(parameter)) {
            return invocation.proceed();
        }
        List<FieldRestore> restores = new ArrayList<>();
        // 按对象身份去重。MyBatis 可能用多个键指向同一实体，重复加密会把密文再加密。
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        try {
            collectEncryptions(parameter, MAX_GRAPH_DEPTH, restores, visited);
            return invocation.proceed();
        } finally {
            // 业务对象还原明文——DB 落密文，内存持明文（临时替换仅作用于 setParameters 期间）
            for (FieldRestore restore : restores) {
                restore.apply();
            }
        }
    }

    /**
     * 读路径：委托后结果行逐个解密（Map/Collection 行不参与）。
     * @param invocation 调用上下文
     * @return 结果行列表
     */
    private Object interceptRead(Invocation invocation) throws Throwable {
        Object result = invocation.proceed();
        if (Objects.isNull(encryptor) || !(result instanceof List<?> rows)) {
            return result;
        }
        // 同一对象只解密一次。再解一次会把明文交给解密器。
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object row : rows) {
            if (seen.add(row)) {
                decryptRow(row);
            }
        }
        return result;
    }

    /**
     * 参数对象图遍历加密（实体/Map/Collection，深度护栏防环）。
     *
     * <p>同一对象只处理一次，按引用判等。必须在写字段之前记入已访问集合，否则第二遍读到的是刚写入的密文。</p>
     *
     * @param target 当前对象
     * @param depth 剩余深度
     * @param restores 还原记录（出参）
     * @param visited 已访问对象集（身份判等）
     */
    private void collectEncryptions(Object target, int depth, List<FieldRestore> restores, Set<Object> visited) {
        if (Objects.isNull(target) || depth <= 0) {
            return;
        }
        if (!visited.add(target)) {
            return;
        }
        if (target instanceof Map<?, ?> map) {
            for (Object value : map.values()) {
                collectEncryptions(value, depth - 1, restores, visited);
            }
            return;
        }
        if (target instanceof Collection<?> collection) {
            for (Object element : collection) {
                collectEncryptions(element, depth - 1, restores, visited);
            }
            return;
        }
        for (EncryptedFieldMeta meta : registry.fieldsOf(target.getClass())) {
            Object value = readField(meta.field(), target);
            if (value instanceof String plain && !plain.isBlank()) {
                writeField(meta.field(), target, requireEncryptor().encrypt(plain));
                restores.add(new FieldRestore(meta.field(), target, plain));
            }
        }
    }

    /**
     * 结果行解密（注册表命中的字段逐个 TextEncryptor.decrypt）。
     * @param row 结果对象
     */
    private void decryptRow(Object row) {
        if (Objects.isNull(row) || row instanceof Map || row instanceof Collection) {
            return;
        }
        for (EncryptedFieldMeta meta : registry.fieldsOf(row.getClass())) {
            Object value = readField(meta.field(), row);
            if (value instanceof String cipher && !cipher.isBlank()) {
                writeField(meta.field(), row, requireEncryptor().decrypt(cipher));
            }
        }
    }

    /**
     * 取加密器。启动检查保证有加密字段时实现存在；这里只防绕过。
     * @return 加密器
     */
    private TextEncryptor requireEncryptor() {
        // 没有实现时失败，避免明文落库。
        return Objects.requireNonNull(encryptor, "TextEncryptor 缺失而加密字段在场——启动断言被绕过");
    }

    /**
     * 反射读字段（访问异常包装 ISE）。
     * @param field 字段
     * @param target 对象
     * @return 字段值
     */
    private Object readField(Field field, Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("加密字段读取失败: " + field, e);
        }
    }

    /**
     * 反射写字段（访问异常包装 ISE）。
     * @param field 字段
     * @param target 对象
     * @param value 新值
     */
    private void writeField(Field field, Object target, Object value) {
        try {
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("加密字段写入失败: " + field, e);
        }
    }

    /**
     * 字段还原对（写路径 finally 逐个回滚——业务对象还原明文）
     *
     * @param field  字段
     * @param target 所属对象
     * @param plain  原明文值
     */
    private record FieldRestore(Field field, Object target, Object plain) {

        private void apply() {
            try {
                field.set(target, plain);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("加密字段还原失败: " + field, e);
            }
        }
    }
}
