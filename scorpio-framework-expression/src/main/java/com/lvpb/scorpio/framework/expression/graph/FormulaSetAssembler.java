package com.lvpb.scorpio.framework.expression.graph;

import com.lvpb.scorpio.framework.expression.compile.ExpressionVariable;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.expression.compile.CompileCache;
import com.lvpb.scorpio.framework.expression.compile.ExpressionValidator;
import com.lvpb.scorpio.framework.expression.compile.VariableScope;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.expression.engine.SandboxedAviatorEngine;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.expression.execute.FormulaSet;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 公式集组装器（35 号 Q8——版本化组装：环检测+深度校验+批量编译）。
 *
 * <p><b>组装四步</b>：①逐条编译+校验（白名单三重校验+LRU 预热）
 * → ②依赖提取（getVariableNames 权威+显式 dependsOn 合并——变量即
 * 字段的隐式依赖）→ ③环检测（DFS 三色标记——环路径进错误信息）+
 * 深度校验（fail-closed）→ ④拓扑排序（Kahn）产出不可变 FormulaSet。</p>
 *
 * <p><b>同版本幂等</b>：重复组装产出等价实例（组装是纯函数——同输入
 * 同输出；调用方可自行缓存组装产物，key=formVersion）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class FormulaSetAssembler {

    private final SandboxedAviatorEngine engine;
    private final ExpressionValidator validator;
    private final CompileCache compileCache;
    private final ScorpioExpressionProperties properties;
    private final long functionSetVersion;

    /**
     * 构造注入。
     *
     * @param engine             沙箱引擎
     * @param validator          三重校验器
     * @param compileCache       编译缓存
     * @param properties         配置面
     * @param functionSetVersion 函数集版本（四元 key 之一）
     */
    public FormulaSetAssembler(SandboxedAviatorEngine engine, ExpressionValidator validator,
                               CompileCache compileCache, ScorpioExpressionProperties properties,
                               long functionSetVersion) {
        this.engine = engine;
        this.validator = validator;
        this.compileCache = compileCache;
        this.properties = properties;
        this.functionSetVersion = functionSetVersion;
    }

    /**
     * 组装公式集。
     *
     * <p><b>白名单扩展</b>（批内消化真缺陷）：公式目标字段自动并入白名单
     * ——依赖链中间字段（grand 依赖 total 的产出）是合法引用（调用方传入
     * 的 scope 只含输入变量）；扩展用临时副本不污染调用方原 scope。</p>
     *
     * @param formVersion 表单版本（版本锁定锚）
     * @param scope       变量白名单（随请求现算——组装时按当前权限裁剪）
     * @param formulas    字段→公式文本（调用方从自己的公式定义存储取）
     * @return 不可变公式集（拓扑序+编译产物就绪——执行期零编译）
     */
    public FormulaSet assemble(String formVersion, VariableScope scope,
                               Map<String, String> formulas) {
        // 公式目标字段并入白名单（链内中间字段合法引用——批内消化真缺陷）
        java.util.Collection<ExpressionVariable> extended =
                new java.util.ArrayList<>(scope.all());
        for (String fieldCode : formulas.keySet()) {
            if (!scope.contains(fieldCode)) {
                extended.add(ExpressionVariable.of(fieldCode));
            }
        }
        VariableScope effectiveScope = VariableScope.of(extended);
        // ① 逐条编译+校验（含 LRU 预热）
        Map<String, FormulaSet.FormulaBinding> bindings = new LinkedHashMap<>();
        Map<String, Set<String>> dependencies = new HashMap<>();
        for (Map.Entry<String, String> entry : formulas.entrySet()) {
            String fieldCode = entry.getKey();
            String text = entry.getValue();
            com.googlecode.aviator.Expression expression = compileWithCache(text, effectiveScope);
            // ② 依赖提取：变量即隐式依赖（目标字段自身的引用剔除——自引用即环；
            // getVariableNames 返回 List——转 Set 去重）
            Set<String> vars = new HashSet<>(expression.getVariableNames());
            vars.remove(fieldCode);
            dependencies.put(fieldCode, vars);
            bindings.put(fieldCode, new FormulaSet.FormulaBinding(
                    fieldCode, expression, text, vars));
        }
        // ③ 环检测+深度校验
        detectCycle(bindings, dependencies);
        validateDepth(dependencies);
        // ④ 拓扑排序
        List<String> order = topologicalSort(dependencies);
        log.info("[scorpio][expression] 公式集组装完成: formVersion={} fields={} ",
                formVersion, bindings.size());
        return FormulaSet.of(formVersion, bindings, order, dependencies);
    }

    /**
     * 编译（四元 key 缓存——miss 时编译+三重校验+回填）。
     */
    private com.googlecode.aviator.Expression compileWithCache(String text, VariableScope scope) {
        String cacheKey = CompileCache.keyOf(text, functionSetVersion,
                scope.fingerprint(), configFingerprint());
        com.googlecode.aviator.Expression cached = compileCache.get(cacheKey);
        if (ObjectUtil.isNotNull(cached)) {
            return cached;
        }
        com.googlecode.aviator.Expression expression = engine.compile(text);
        // 三重校验（白名单/函数表/长度——与文本入口同一套；getVariableNames
        // 返回 List——转 Set 适配校验器签名）
        validator.validate(text, new java.util.HashSet<>(expression.getVariableNames()), scope);
        compileCache.put(cacheKey, expression);
        return expression;
    }

    /**
     * 引擎配置指纹（四元 key 之四——超时/循环上限等配置变化防旧产物误用）。
     */
    private String configFingerprint() {
        return properties.getTimeout() + ":" + properties.getMaxLoopCount()
                + ":" + properties.getMaxStackDepth();
    }

    /**
     * 环检测（DFS 三色标记——白/灰/黑；灰→灰 即环，环路径进错误信息）。
     */
    private void detectCycle(Map<String, FormulaSet.FormulaBinding> bindings,
                             Map<String, Set<String>> dependencies) {
        Map<String, Integer> color = new HashMap<>(); // 0=white 1=gray 2=black
        for (String field : bindings.keySet()) {
            if (color.getOrDefault(field, 0) == 0) {
                List<String> path = new ArrayList<>();
                if (dfsCycle(field, dependencies, color, path)) {
                    throw new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED, "循环依赖: " + String.join(" -> ", path), null);
                }
            }
        }
    }

    private boolean dfsCycle(String field, Map<String, Set<String>> dependencies,
                             Map<String, Integer> color, List<String> path) {
        color.put(field, 1);
        path.add(field);
        for (String dep : dependencies.getOrDefault(field, Set.of())) {
            if (!dependencies.containsKey(dep)) {
                continue; // 非公式字段（纯输入变量）不参与环
            }
            int depColor = color.getOrDefault(dep, 0);
            if (depColor == 1) {
                path.add(dep);
                return true; // 灰→灰：环
            }
            if (depColor == 0 && dfsCycle(dep, dependencies, color, path)) {
                return true;
            }
        }
        color.put(field, 2);
        path.removeLast();
        return false;
    }

    /**
     * 依赖深度校验（fail-closed——深链是模型设计问题的信号）。
     *
     * <p>实现：按拓扑序动态规划最长链——每字段的深度=其公式依赖中最大
     * 深度+1；超 max-dependency-depth 即组装失败。</p>
     */
    private void validateDepth(Map<String, Set<String>> dependencies) {
        Map<String, Integer> depth = new HashMap<>();
        for (String field : topologicalSort(dependencies)) {
            int max = 0;
            for (String dep : dependencies.getOrDefault(field, Set.of())) {
                max = Math.max(max, depth.getOrDefault(dep, 0));
            }
            depth.put(field, max + 1);
        }
        for (Map.Entry<String, Integer> entry : depth.entrySet()) {
            if (entry.getValue() > properties.getMaxDependencyDepth()) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "字段 " + entry.getKey() + " 依赖深度 " + entry.getValue()
                                + " 超上限 " + properties.getMaxDependencyDepth(), null);
            }
        }
    }

    /**
     * 拓扑排序（Kahn——依赖在前被依赖在后）。
     */
    private List<String> topologicalSort(Map<String, Set<String>> dependencies) {
        Map<String, Integer> inDegree = new HashMap<>();
        dependencies.forEach((field, deps) -> {
            inDegree.putIfAbsent(field, 0);
            for (String dep : deps) {
                if (dependencies.containsKey(dep)) {
                    inDegree.merge(field, 1, Integer::sum);
                }
            }
        });
        List<String> order = new ArrayList<>(inDegree.size());
        List<String> ready = new ArrayList<>(inDegree.keySet().stream()
                .filter(f -> inDegree.get(f) == 0).toList());
        while (!ready.isEmpty()) {
            String current = ready.removeLast();
            order.add(current);
            for (Map.Entry<String, Set<String>> entry : dependencies.entrySet()) {
                if (entry.getValue().contains(current)) {
                    int remaining = inDegree.merge(entry.getKey(), -1, Integer::sum);
                    if (remaining == 0) {
                        ready.add(entry.getKey());
                    }
                }
            }
        }
        return order;
    }
}
