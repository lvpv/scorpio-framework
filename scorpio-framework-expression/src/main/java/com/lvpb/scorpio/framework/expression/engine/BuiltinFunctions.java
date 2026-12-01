package com.lvpb.scorpio.framework.expression.engine;

import cn.hutool.core.util.ObjectUtil;
import com.googlecode.aviator.runtime.function.AbstractFunction;
import com.googlecode.aviator.runtime.type.AviatorBigInt;
import com.googlecode.aviator.runtime.type.AviatorBoolean;
import com.googlecode.aviator.runtime.type.AviatorDouble;
import com.googlecode.aviator.runtime.type.AviatorLong;
import com.googlecode.aviator.runtime.type.AviatorNil;
import com.googlecode.aviator.runtime.type.AviatorObject;
import com.googlecode.aviator.runtime.type.AviatorString;
import com.googlecode.aviator.runtime.type.AviatorType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 内置函数集（35 号 Q5——五系 ~25，全部 AbstractFunction 显式注册）。
 *
 * <p><b>三层结构</b>（Q5 裁决+双层评审修正）：Aviator 原生<b>非静态系</b>
 * 可用（string.contains/seq.include 等）；<b>math 系静态函数在空类白名单
 * 沙箱内不可用</b>（StaticMethods 禁用→FunctionNotFoundException——评审
 * 实证）——本类 math 8 是<b>必要补齐</b>非一致性包装；date 4/logic 的
 * coalesce/isEmpty 是 Aviator 没有的表单场景差异化。函数体内部调 Java
 * 不受沙箱限制（沙箱只管表达式语法层）。</p>
 *
 * <p><b>批内消化坑（关键）</b>：env 变量在 Aviator 求值中包装为
 * AviatorJavaType——{@code getValue(null)} 会经 getValueFromEnv 解引用
 * env，null env 直接抛"变量找不到"。因此<b>所有 getValue 必须传真实
 * env</b>（字面量类型的 getValue 忽略 env——统一传保持一致性）。</p>
 *
 * @author lvpb
 */
public final class BuiltinFunctions {

    private BuiltinFunctions() {
    }

    /**
     * 注册全部内置函数（装配期一次性——运行期锁定）。
     *
     * @param engine 沙箱引擎
     */
    public static void registerAll(SandboxedAviatorEngine engine) {
        registerMath(engine);
        registerString(engine);
        registerDate(engine);
        registerLogic(engine);
        registerSeq(engine);
    }

    // ==================== math 系 8（必要补齐——沙箱内原生不可用） ====================

    private static void registerMath(SandboxedAviatorEngine engine) {
        engine.instance().addFunction(fn("math.abs", 1, (env, args) -> {
            Number number = toNumber(env, args[0]);
            if (number instanceof Long l) {
                return AviatorLong.valueOf(Math.abs(l));
            }
            return AviatorDouble.valueOf(Math.abs(number.doubleValue()));
        }));
        engine.instance().addFunction(fn("math.round", 1, (env, args) ->
                AviatorLong.valueOf(Math.round(toNumber(env, args[0]).doubleValue()))));
        engine.instance().addFunction(fn("math.floor", 1, (env, args) ->
                AviatorDouble.valueOf(Math.floor(toNumber(env, args[0]).doubleValue()))));
        engine.instance().addFunction(fn("math.ceil", 1, (env, args) ->
                AviatorDouble.valueOf(Math.ceil(toNumber(env, args[0]).doubleValue()))));
        engine.instance().addFunction(fn("math.max", 2, (env, args) ->
                toNumber(env, args[0]).doubleValue() >= toNumber(env, args[1]).doubleValue()
                        ? numeric(env, args[0]) : numeric(env, args[1])));
        engine.instance().addFunction(fn("math.min", 2, (env, args) ->
                toNumber(env, args[0]).doubleValue() <= toNumber(env, args[1]).doubleValue()
                        ? numeric(env, args[0]) : numeric(env, args[1])));
        engine.instance().addFunction(fn("math.pow", 2, (env, args) ->
                AviatorDouble.valueOf(Math.pow(toNumber(env, args[0]).doubleValue(),
                        toNumber(env, args[1]).doubleValue()))));
        engine.instance().addFunction(fn("math.sqrt", 1, (env, args) ->
                AviatorDouble.valueOf(Math.sqrt(toNumber(env, args[0]).doubleValue()))));
    }

    // ==================== string 系 7 ====================

    private static void registerString(SandboxedAviatorEngine engine) {
        engine.instance().addFunction(fn("string.length", 1, (env, args) ->
                AviatorLong.valueOf(string(env, args[0]).length())));
        engine.instance().addFunction(fn("string.contains", 2, (env, args) ->
                AviatorBoolean.valueOf(string(env, args[0]).contains(string(env, args[1])))));
        engine.instance().addFunction(fn("string.startsWith", 2, (env, args) ->
                AviatorBoolean.valueOf(string(env, args[0]).startsWith(string(env, args[1])))));
        engine.instance().addFunction(fn("string.endsWith", 2, (env, args) ->
                AviatorBoolean.valueOf(string(env, args[0]).endsWith(string(env, args[1])))));
        engine.instance().addFunction(fn("string.indexOf", 2, (env, args) ->
                AviatorLong.valueOf(string(env, args[0]).indexOf(string(env, args[1])))));
        engine.instance().addFunction(fn("string.replace", 3, (env, args) ->
                new AviatorString(string(env, args[0]).replace(
                        string(env, args[1]), string(env, args[2])))));
        engine.instance().addFunction(fn("string.substring", 2, (env, args) ->
                new AviatorString(string(env, args[0]).substring(
                        (int) toNumber(env, args[1]).longValue()))));
    }

    // ==================== date 系 4（Aviator 没有——表单高频） ====================

    private static void registerDate(SandboxedAviatorEngine engine) {
        engine.instance().addFunction(fn("date.now", 0, (env, args) ->
                new AviatorString(LocalDateTime.now()
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))));
        engine.instance().addFunction(fn("date.today", 0, (env, args) ->
                new AviatorString(LocalDate.now().toString())));
        engine.instance().addFunction(fn("date.diffDays", 2, (env, args) -> {
            LocalDate start = LocalDate.parse(string(env, args[0]));
            LocalDate end = LocalDate.parse(string(env, args[1]));
            return AviatorLong.valueOf(ChronoUnit.DAYS.between(start, end));
        }));
        engine.instance().addFunction(fn("date.addDays", 2, (env, args) -> {
            LocalDate base = LocalDate.parse(string(env, args[0]));
            return new AviatorString(base.plusDays(toNumber(env, args[1]).longValue()).toString());
        }));
    }

    // ==================== logic 系 3（coalesce/isEmpty 是补的） ====================

    private static void registerLogic(SandboxedAviatorEngine engine) {
        engine.instance().addFunction(fn("logic.if", 3, (env, args) ->
                truthy(env, args[0]) ? args[1] : args[2]));
        engine.instance().addFunction(fn("logic.coalesce", 2, (env, args) ->
                isNil(env, args[0]) ? args[1] : args[0]));
        engine.instance().addFunction(fn("logic.isEmpty", 1, (env, args) -> {
            if (isNil(env, args[0])) {
                return AviatorBoolean.TRUE;
            }
            Object raw = args[0].getValue(env);
            if (raw instanceof String s) {
                return AviatorBoolean.valueOf(s.isEmpty());
            }
            if (raw instanceof List<?> list) {
                return AviatorBoolean.valueOf(list.isEmpty());
            }
            if (raw instanceof Map<?, ?> map) {
                return AviatorBoolean.valueOf(map.isEmpty());
            }
            return AviatorBoolean.FALSE;
        }));
    }

    // ==================== seq 系 3 ====================

    private static void registerSeq(SandboxedAviatorEngine engine) {
        engine.instance().addFunction(fn("seq.list", -1, (env, args) -> {
            List<Object> list = new ArrayList<>();
            for (AviatorObject arg : args) {
                list.add(arg.getValue(env));
            }
            return javaLike(list);
        }));
        engine.instance().addFunction(fn("seq.set", -1, (env, args) -> {
            Set<Object> set = new HashSet<>();
            for (AviatorObject arg : args) {
                set.add(arg.getValue(env));
            }
            return javaLike(new ArrayList<>(set));
        }));
        engine.instance().addFunction(fn("seq.map", -1, (env, args) -> {
            Map<Object, Object> map = new LinkedHashMap<>();
            for (int i = 0; i + 1 < args.length; i += 2) {
                map.put(args[i].getValue(env), args[i + 1].getValue(env));
            }
            return javaLike(map);
        }));
    }

    // ==================== 函数工厂与工具 ====================

    /**
     * 函数工厂（0~4 参固定重载——5+ 参走 AbstractFunction 缺省 throwArity；
     * seq 系变长上限 4 参嵌套构造不追求无限变长）。
     */
    private static AbstractFunction fn(String name, int arity, Invoker invoker) {
        return new AbstractFunction() {
            @Override
            public String getName() {
                return name;
            }

            @Override
            public AviatorObject call(Map<String, Object> env) {
                return check(arity, invoker, env, new AviatorObject[0]);
            }

            @Override
            public AviatorObject call(Map<String, Object> env, AviatorObject arg1) {
                return check(arity, invoker, env, new AviatorObject[]{arg1});
            }

            @Override
            public AviatorObject call(Map<String, Object> env, AviatorObject arg1, AviatorObject arg2) {
                return check(arity, invoker, env, new AviatorObject[]{arg1, arg2});
            }

            @Override
            public AviatorObject call(Map<String, Object> env, AviatorObject arg1,
                                      AviatorObject arg2, AviatorObject arg3) {
                return check(arity, invoker, env, new AviatorObject[]{arg1, arg2, arg3});
            }

            @Override
            public AviatorObject call(Map<String, Object> env, AviatorObject arg1,
                                      AviatorObject arg2, AviatorObject arg3, AviatorObject arg4) {
                return check(arity, invoker, env, new AviatorObject[]{arg1, arg2, arg3, arg4});
            }
        };
    }

    /**
     * 调用器（env 直传——AviatorJavaType 的 getValue 必须带真实 env）。
     */
    private interface Invoker {
        AviatorObject invoke(Map<String, Object> env, AviatorObject[] args);
    }

    private static AviatorObject check(int arity, Invoker invoker, Map<String, Object> env,
                                       AviatorObject[] args) {
        if (arity >= 0 && args.length != arity) {
            throw new IllegalArgumentException("函数参数数量不符: 期望 " + arity + " 实际 " + args.length);
        }
        return invoker.invoke(env, args);
    }

    private static Number toNumber(Map<String, Object> env, AviatorObject object) {
        if (isNil(env, object)) {
            throw new IllegalArgumentException("数值参数为空");
        }
        Object value = object.getValue(env);
        if (value instanceof Integer i) {
            // Integer 归一 Long（env 传参的常见装箱形态——math.abs(-5) 保持整数
            // 语义返回 5 而非 5.0；批内消化：原实现走 double 分支致整数语义漂移）
            return i.longValue();
        }
        if (value instanceof Number number) {
            return number;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return Double.parseDouble(String.valueOf(value));
        }
    }

    private static AviatorObject numeric(Map<String, Object> env, AviatorObject object) {
        Object value = object.getValue(env);
        if (value instanceof Long || value instanceof Integer) {
            return AviatorLong.valueOf(((Number) value).longValue());
        }
        if (value instanceof java.math.BigInteger bigInt) {
            return new AviatorBigInt(bigInt);
        }
        return AviatorDouble.valueOf(((Number) value).doubleValue());
    }

    private static String string(Map<String, Object> env, AviatorObject object) {
        if (isNil(env, object)) {
            return "";
        }
        Object value = object.getValue(env);
        return String.valueOf(value);
    }

    private static boolean truthy(Map<String, Object> env, AviatorObject object) {
        if (isNil(env, object)) {
            return false;
        }
        Object value = object.getValue(env);
        if (value instanceof Boolean b) {
            return b;
        }
        return ObjectUtil.isNotNull(value);
    }

    private static boolean isNil(Map<String, Object> env, AviatorObject object) {
        return ObjectUtil.isNull(object) || object == AviatorNil.NIL || object.getValue(env) == null;
    }

    /**
     * Java 值载体（seq 系返回形态——AviatorObject 包装的 Java 集合）。
     */
    private static AviatorObject javaLike(Object javaValue) {
        return new AviatorObject() {
            @Override
            public int innerCompare(AviatorObject other, Map<String, Object> env) {
                return 0;
            }

            @Override
            public AviatorType getAviatorType() {
                return AviatorType.JavaType;
            }

            @Override
            public Object getValue(Map<String, Object> env) {
                return javaValue;
            }
        };
    }
}
