package com.lvpb.scorpio.framework.mybatis.interceptor;

import cn.hutool.core.util.ObjectUtil;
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
 * 落库字段加密拦截器（23 号 Q3 裁决 A——旧平台姿势采纳 + forge 坑规避）
 *
 * <p><b>写路径</b>（ParameterHandler.setParameters）：参数对象图内加密字段
 * 临时替换为密文 → 委托原 handler → <b>finally 还原明文</b>——业务对象全程
 * 持有明文（免旧平台"保存后实体变密文"的认知陷阱）。对象图遍历：实体直引 /
 * Map 参数（MP 的 et/ew 包装）/ Collection 参数（批量），深度护栏防环。</p>
 *
 * <p><b>读路径</b>（ResultSetHandler.handleResultSets）：结果实体加密字段逐个
 * 解密（FPC1 → 明文；存量明文按 legacy-read 策略透传/拒读——语义在
 * TextEncryptor 实现侧，本拦截器只做字段路由）。Map 结果不参与（无属性可映射）。</p>
 *
 * <p><b>装配语义</b>：encryptor 可空——容器无 core.TextEncryptor 时透传零干预
 * （此时注册表必为空，否则启动期 S-Fail 拒绝——见 mybatis 装配类断言）。
 * 互不相识纪律：本类只 import core 契约与 MyBatis API。</p>
 *
 * <p><b>已知边界</b>（注解 Javadoc 同述）：Wrapper set/eq 值不加密、加密列
 * 不可等值查询、结果 Map 不解密。</p>
 *
 * <p><b>遍历去重</b>（F32）：MyBatis 对带 @Param 的单参方法（MP updateById
 * 等）构造 ParamMap 以 et/param1 双键别名引用同一实体——对象图按身份判等
 * 去重，同对象只加密/解密一次，杜绝"密文的密文"落库。</p>
 *
 * @author lvpb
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

    /**
     * 加密字段注册表（快速路径判空 + 字段路由）
     */
    private final EncryptedFieldRegistry registry;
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
        if (ObjectUtil.isNull(encryptor) || ObjectUtil.isNull(parameter)) {
            return invocation.proceed();
        }
        List<FieldRestore> restores = new ArrayList<>();
        // F32：对象图按身份去重——MyBatis 对带 @Param 的单参方法构造 ParamMap
        // {et: entity, param1: entity} 双键别名引用同一实体（updateById 真实形态）；
        // 不去重则第二遍遍历读到第一遍刚写入的密文再加密——密文的密文落库（读侧只解一层出脏数据）。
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
        if (ObjectUtil.isNull(encryptor) || !(result instanceof List<?> rows)) {
            return result;
        }
        // F32 对称防御：同对象重复入列只解密一次（二次解密会把明文喂给解密器——FPC1 头校验失败）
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
     * <p><b>身份去重</b>（F32）：同一对象（Map/Collection/实体）在一次遍历中
     * 只处理一次——按 {@code ==} 判等（实体 equals 可能按业务键）。覆盖：
     * ParamMap 键别名（et/param1 同实体）、Collection 重复元素、嵌套容器
     * 交叉引用。去重必须在"写字段"之前生效，否则第二遍读到的是第一遍刚写入
     * 的密文。</p>
     *
     * @param target 当前对象
     * @param depth 剩余深度
     * @param restores 还原记录（出参）
     * @param visited 已访问对象集（身份判等）
     */
    private void collectEncryptions(Object target, int depth, List<FieldRestore> restores, Set<Object> visited) {
        if (ObjectUtil.isNull(target) || depth <= 0) {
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
        if (ObjectUtil.isNull(row) || row instanceof Map || row instanceof Collection) {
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
     * 加密器非空断言（启动 S-Fail 保证在场——理论不可达的防御性 fail-closed）。
     * @return 加密器
     */
    private TextEncryptor requireEncryptor() {
        // 启动断言保证"有加密字段必有实现"——此处理论不可达，防御性 fail-closed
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
