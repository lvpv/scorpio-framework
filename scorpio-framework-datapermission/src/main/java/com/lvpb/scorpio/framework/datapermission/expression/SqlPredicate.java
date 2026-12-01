package com.lvpb.scorpio.framework.datapermission.expression;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 结构化 SQL 谓词（19 号规格——04 号红线"不做字符串拼接"的兑现载体）
 *
 * <p><b>设计契约</b>：所有数据权限条件经 JSqlParser 结构化 Expression 构建并回译——
 * 与 forge 的 {@code <sql>} 模板字符串替换（注入风险）划清界限。SPI（自定义范围码/
 * 部门闭包）返回本对象族而非 SQL 文本；框架负责转译为 JSqlParser Expression
 * 并保证标识符合法性校验（防注入）。</p>
 *
 * <p><b>四种形态</b>：等值 / IN 集合 / IN 子查询 / 原生预构建表达式（复杂场景）。
 * 列名由调用方（框架 handler）在转译时统一拼接限定——谓词自身不持有列
 * （三面分治：2026-11-01 用户审查修正——冗余 column 字段已删）。</p>
 *
 * @author lvpb
 */
public final class SqlPredicate {

    /**
     * 谓词类型
     */
    public enum Type {
        /**
         * column = value
         */
        EQUALS,
        /**
         * column IN (v1, v2, …)
         */
        IN,
        /**
         * column IN (SELECT …)——子查询实时展开（Q1 裁决兼容形态：业务自选）
         */
        IN_SUBQUERY,
        /**
         * 业务预构建的完整条件（如 EXISTS 关联子查询）——内容经业务保证合法
         */
        RAW
    }

    private final Type type;
    private final Object value;
    private final Collection<?> values;
    private final String subquery;
    private final net.sf.jsqlparser.expression.Expression rawExpression;

    private SqlPredicate(Type type, Object value, Collection<?> values,
                         String subquery, net.sf.jsqlparser.expression.Expression rawExpression) {
        this.type = type;
        this.value = value;
        this.values = values;
        this.subquery = subquery;
        this.rawExpression = rawExpression;
    }

    /**
     * 等值谓词：{@code column = value}。
     *
     * @param column 列名（须合法标识符）
     * @param value  值（数字/字符串——null 按恒假兜底）
     * @return 谓词
     */
    public static SqlPredicate equals(String column, Object value) {
        return new SqlPredicate(Type.EQUALS, value, null, null, null);
    }

    /**
     * 集合谓词：{@code column IN (v1, v2, …)}（Q1 裁决默认形态——部门闭包展开等场景）。
     *
     * @param column 列名
     * @param values 值集合（数字/字符串——空集合恒假兜底）
     * @return 谓词
     */
    public static SqlPredicate in(String column, Collection<?> values) {
        return new SqlPredicate(Type.IN, null, values, null, null);
    }

    /**
     * 子查询谓词：{@code column IN (SELECT …)}（Q1 裁决兼容形态——超大组织树业务自选）。
     *
     * @param column   列名
     * @param subquery 完整子查询语句（不含外层括号——空/非法恒假兜底）
     * @return 谓词
     */
    public static SqlPredicate inSubquery(String column, String subquery) {
        return new SqlPredicate(Type.IN_SUBQUERY, null, null, subquery, null);
    }

    /**
     * 原生谓词（复杂关联场景——如流程经手人 EXISTS）。
     *
     * <p><b>防注入责任</b>：SPI 实现方保证合法性（框架侧经 parseCondExpression
     * 解析失败时 fail-closed 恒假兜底——19 号 fail-closed-on-error）。</p>
     *
     * @param raw JSqlParser Expression（业务预构建——null 恒假兜底）
     * @return 谓词
     */
    public static SqlPredicate raw(net.sf.jsqlparser.expression.Expression raw) {
        return new SqlPredicate(Type.RAW, null, null, null, raw);
    }

    /**
     * 转译为 JSqlParser Expression（框架唯一转译入口）。
     *
     * @param qualifiedColumn 带别名的完整列名（框架拼接——含别名校验）
     * @return 结构化条件（恒不返回 null）
     */
    public net.sf.jsqlparser.expression.Expression toExpression(String qualifiedColumn) {
        return switch (type) {
            case EQUALS -> buildEquals(qualifiedColumn);
            case IN -> buildIn(qualifiedColumn);
            case IN_SUBQUERY -> buildInSubquery(qualifiedColumn);
            case RAW -> ObjectUtil.defaultIfNull(rawExpression, this::alwaysFalse);
        };
    }

    /**
     * 谓词类型访问器（框架聚合判断用）。
     *
     * @return 类型
     */
    public Type type() {
        return type;
    }

    /**
     * 等值转译（值 null → 恒假兜底）。
     */
    private net.sf.jsqlparser.expression.Expression buildEquals(String qualifiedColumn) {
        if (ObjectUtil.isNull(value)) {
            return alwaysFalse();
        }
        EqualsTo equalsTo = new EqualsTo();
        equalsTo.setLeftExpression(new Column(qualifiedColumn));
        equalsTo.setRightExpression(toValueExpression(value));
        return equalsTo;
    }

    /**
     * IN 集合转译（判空经 hutool——CONVENTIONS；空集恒假）。
     */
    private net.sf.jsqlparser.expression.Expression buildIn(String qualifiedColumn) {
        List<net.sf.jsqlparser.expression.Expression> list = new ArrayList<>();
        if (CollUtil.isNotEmpty(values)) {
            for (Object v : values) {
                if (ObjectUtil.isNotNull(v)) {
                    list.add(toValueExpression(v));
                }
            }
        }
        if (CollUtil.isEmpty(list)) {
            // 空集合恒假（无部门/无下级的 fail-safe 兜底）
            return alwaysFalse();
        }
        InExpression in = new InExpression();
        in.setLeftExpression(new Column(qualifiedColumn));
        // 泛型显式（2026-11-01 用户审查修复）：裸类型引用触发 raw-use + unchecked-call 警告——
        // 泛型参数显式传导（Expression extends 上界）消灭两处编译器警告
        in.setRightExpression(new ParenthesedExpressionList<>(
                new ExpressionList<net.sf.jsqlparser.expression.Expression>(list)));
        return in;
    }

    /**
     * IN 子查询转译（解析失败 fail-closed 恒假——防注入红线）。
     */
    private net.sf.jsqlparser.expression.Expression buildInSubquery(String qualifiedColumn) {
        if (StrUtil.isBlank(subquery)) {
            return alwaysFalse();
        }
        try {
            InExpression in = new InExpression();
            in.setLeftExpression(new Column(qualifiedColumn));
            in.setRightExpression(net.sf.jsqlparser.parser.CCJSqlParserUtil
                    .parseCondExpression("(" + subquery + ")"));
            return in;
        } catch (Exception e) {
            // 解析失败 → fail-closed 恒假（防注入红线）
            return alwaysFalse();
        }
    }

    /**
     * 值表达式（Long 直用 / 其余按字符串字面量）。
     */
    private net.sf.jsqlparser.expression.Expression toValueExpression(Object v) {
        if (v instanceof Number number) {
            return new LongValue(number.longValue());
        }
        return new StringValue(String.valueOf(v));
    }

    /**
     * 恒假（1=0——fail-safe 兜底）。
     */
    private net.sf.jsqlparser.expression.Expression alwaysFalse() {
        return new EqualsTo(new LongValue(1), new LongValue(0));
    }
}

