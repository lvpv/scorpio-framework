package com.lvpb.scorpio.framework.expression.service;

import com.lvpb.scorpio.framework.expression.compile.VariableScope;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionContext;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionEngine;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionResult;
import com.lvpb.scorpio.framework.expression.execute.FormulaSet;
import com.lvpb.scorpio.framework.expression.graph.FormulaSetAssembler;

import java.util.Map;

/**
 * 表单一站式入口：组装依赖图后按 STRICT/LENIENT 求值。
 */
public class FormExpressionFacade {

    private final FormulaSetAssembler assembler;
    private final FormulaExecutionEngine executionEngine;

    public FormExpressionFacade(FormulaSetAssembler assembler,
                                FormulaExecutionEngine executionEngine) {
        this.assembler = assembler;
        this.executionEngine = executionEngine;
    }

    /**
     * 组装并执行。调用方持有公式定义；本方法不落库。
     */
    public FormulaExecutionResult evaluate(String formVersion,
                                           VariableScope scope,
                                           Map<String, String> formulas,
                                           FormulaExecutionContext context,
                                           FormulaExecutionEngine.Mode mode) {
        FormulaSet set = assembler.assemble(formVersion, scope, formulas);
        return executionEngine.execute(set, context, mode);
    }
}
