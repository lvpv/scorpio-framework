package com.lvpb.scorpio.framework.expression.compile;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 变量白名单（调用方按权限裁剪后传入，随请求现算不缓存）。
 *
 * <p><b>白名单即权限边界</b>：表单场景每次渲染/提交时按当前用户权限
 * 现算字段清单——公式作者物理上看不见无权字段（引用即编译失败）。
 * 权限变化即刻生效（不用等缓存过期）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class VariableScope {

    private final Map<String, ExpressionVariable> variables;

    private VariableScope(Map<String, ExpressionVariable> variables) {
        this.variables = variables;
    }

    /**
     * 构建白名单。
     *
     * @param variables 变量清单
     * @return 白名单
     */
    public static VariableScope of(ExpressionVariable... variables) {
        Map<String, ExpressionVariable> map = new LinkedHashMap<>();
        for (ExpressionVariable variable : variables) {
            map.put(variable.code(), variable);
        }
        return new VariableScope(map);
    }

    /**
     * 构建白名单（集合形态）。
     *
     * @param variables 变量清单
     * @return 白名单
     */
    public static VariableScope of(Collection<ExpressionVariable> variables) {
        Map<String, ExpressionVariable> map = new LinkedHashMap<>();
        for (ExpressionVariable variable : variables) {
            map.put(variable.code(), variable);
        }
        return new VariableScope(map);
    }

    /**
     * 变量是否在白名单。
     *
     * @param code 变量编码
     * @return true 在
     */
    public boolean contains(String code) {
        return variables.containsKey(code);
    }

    /**
     * 取变量定义。
     *
     * @param code 变量编码
     * @return 变量定义（null=不在白名单）
     */
    public ExpressionVariable get(String code) {
        return variables.get(code);
    }

    /**
     * 白名单指纹（编译缓存四元 key 之一——同文本不同白名单不误命中）。
     *
     * @return 指纹串（变量编码排序拼接 hash）
     */
    public String fingerprint() {
        StringBuilder builder = new StringBuilder();
        variables.keySet().stream().sorted().forEach(code -> builder.append(code).append(','));
        return Integer.toHexString(builder.toString().hashCode());
    }

    /**
     * 变量清单（只读视图）。
     *
     * @return 变量集
     */
    public Collection<ExpressionVariable> all() {
        return variables.values();
    }
}