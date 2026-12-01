package com.lvpb.scorpio.example.genericexpression;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.expression.compile.ExpressionVariable;
import com.lvpb.scorpio.framework.expression.compile.VariableScope;
import com.lvpb.scorpio.framework.expression.service.ExpressionService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 expression：沙箱求值与未知变量 fail-fast。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericExpressionIT {

    /** 求值门面 */
    @Autowired
    private ExpressionService expressionService;

    /** 正常公式 */
    @Test
    void evaluateSimpleFormula() {
        VariableScope scope = VariableScope.of(
                ExpressionVariable.of("amount", ExpressionVariable.ValueType.NUMBER));
        Object result = expressionService.evaluate(
                "amount > 1000 ? '大单' : '小单'", scope, Map.of("amount", 1500));
        assertThat(result).isEqualTo("大单");
    }

    /** 未知变量编译期拒绝 */
    @Test
    void unknownVariableRejected() {
        VariableScope scope = VariableScope.of(
                ExpressionVariable.of("amount", ExpressionVariable.ValueType.NUMBER));
        assertThatThrownBy(() -> expressionService.evaluate("qty * 2", scope, Map.of()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未知变量");
    }
}
