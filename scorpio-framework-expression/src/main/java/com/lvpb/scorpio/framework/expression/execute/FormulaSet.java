package com.lvpb.scorpio.framework.expression.execute;

import cn.hutool.core.util.ObjectUtil;
import com.googlecode.aviator.Expression;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 公式集（35 号 Q6/Q8——不可变四件套核心载体）。
 *
 * <p><b>不可变契约</b>（Q8 裁决）：组装后不可改（字段公式绑定/依赖序
 * 全部冻结）——要改=新 FormulaSet（版本锁定语义：旧流程实例继续用旧集）。
 * 组装权归调用方（表单/流程模块从自己的公式定义存储构建）；同版本
 * 重复组装幂等；单表达式场景走 ExpressionService 不经本类。</p>
 *
 * @author lvpb
 */
public final class FormulaSet {

    private final String formVersion;
    private final Map<String, FormulaBinding> bindings;
    private final List<String> topologicalOrder;
    private final Map<String, Set<String>> dependencies;

    private FormulaSet(String formVersion, Map<String, FormulaBinding> bindings,
                       List<String> topologicalOrder, Map<String, Set<String>> dependencies) {
        this.formVersion = formVersion;
        this.bindings = Map.copyOf(bindings);
        this.topologicalOrder = List.copyOf(topologicalOrder);
        this.dependencies = Map.copyOf(dependencies);
    }

    /**
     * 组装（公开但契约限定：仅 FormulaSetAssembler 调用——javadoc 纪律
     * 代替包私有[assembler 跨包]；业务方经组装器间接获得实例，不直接
     * 构造——保持不可变契约的单一入口）。
     *
     * @param formVersion     表单版本
     * @param bindings        字段→公式绑定
     * @param topologicalOrder 拓扑执行序
     * @param dependencies    字段→依赖集（用于级联跳过判定）
     * @return 公式集
     */
    public static FormulaSet of(String formVersion, Map<String, FormulaBinding> bindings,
                                List<String> topologicalOrder, Map<String, Set<String>> dependencies) {
        return new FormulaSet(formVersion, bindings, topologicalOrder, dependencies);
    }

    /**
     * 表单版本。
     *
     * @return 版本标识
     */
    public String formVersion() {
        return formVersion;
    }

    /**
     * 字段绑定（只读）。
     *
     * @return 字段→绑定
     */
    public Map<String, FormulaBinding> bindings() {
        return bindings;
    }

    /**
     * 拓扑执行序（依赖在前被依赖在后）。
     *
     * @return 字段序（只读）
     */
    public List<String> topologicalOrder() {
        return topologicalOrder;
    }

    /**
     * 依赖关系（只读——级联跳过判定用）。
     *
     * @return 字段→其依赖的字段集
     */
    public Map<String, Set<String>> dependencies() {
        return dependencies;
    }

    /**
     * 字段公式绑定（单条——表达式产物+上下文锚）。
     *
     * @param fieldCode   目标字段（求值结果回填位）
     * @param expression  编译产物（组装期已编译——执行期零编译）
     * @param sourceText  表达式原文（trace 与错误摘要用）
     * @param dependsOn   直接依赖字段集（拓扑构建的输入）
     */
    public record FormulaBinding(
            String fieldCode,
            Expression expression,
            String sourceText,
            Set<String> dependsOn) {

        /**
         * 表达式摘要（Q7——前 64 字符+hash，日志不落全文）。
         *
         * @return 摘要
         */
        public String digest() {
            String text = ObjectUtil.isNull(sourceText) ? "" : sourceText;
            String head = text.length() > 64 ? text.substring(0, 64) + "..." : text;
            return head + " (#" + Integer.toHexString(text.hashCode()) + ")";
        }
    }

    /**
     * 依赖集便捷访问（级联判定）。
     *
     * @param fieldCode 字段
     * @return 依赖集（空集=无依赖）
     */
    public @Nullable Set<String> dependsOnOf(String fieldCode) {
        return dependencies.getOrDefault(fieldCode, Set.of());
    }
}
