package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.expression.compile.ExpressionVariable;
import com.lvpb.scorpio.framework.expression.compile.VariableScope;
import com.lvpb.scorpio.framework.expression.service.ExpressionService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台公式探针：表单字段沙箱求值（公式定义仍在平台元数据，不在 L1）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/expression")
public class PlatformExpressionController {

    /** 表达式门面 */
    private final ExpressionService expressionService;

    /**
     * @param expressionService 表达式门面
     */
    public PlatformExpressionController(ExpressionService expressionService) {
        this.expressionService = expressionService;
    }

    /**
     * 按金额求展示档。
     *
     * @param amount 表单金额字段
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "1500") long amount) {
        VariableScope scope = VariableScope.of(
                ExpressionVariable.of("amount", ExpressionVariable.ValueType.NUMBER));
        Object label = expressionService.evaluate(
                "amount > 1000 ? '大单' : '小单'", scope, Map.of("amount", amount));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amount);
        body.put("label", label);
        return ActionResult.success(body);
    }
}
