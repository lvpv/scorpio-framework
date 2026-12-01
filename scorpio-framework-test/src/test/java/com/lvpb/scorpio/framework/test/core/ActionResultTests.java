package com.lvpb.scorpio.framework.test.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * ActionResult 契约：成功码、失败码、traceId 透传。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class ActionResultTests {

    @AfterEach
    void resetTrace() {
        TraceContext.clear();
    }

    /** 成功响应 code=200 且 isSuccess */
    @Test
    void successHasCode200() {
        ActionResult<String> result = ActionResult.success("ok");
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getCode()).isEqualTo(200L);
        assertThat(result.getData()).isEqualTo("ok");
    }

    /** 失败响应携带 11 位异常码 */
    @Test
    void errorCarriesExceptionCode() {
        ActionResult<Void> result = ActionResult.error(CoreExceptionCode.INVALID_PARAM);
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getCode()).isEqualTo(CoreExceptionCode.INVALID_PARAM.code());
        assertThat(result.getMessage()).isEqualTo(CoreExceptionCode.INVALID_PARAM.message());
    }

    /** 工厂从 TraceContext 填充 traceId */
    @Test
    void buildFillsTraceIdFromContext() {
        TraceContext.setTraceId("t-1");
        ActionResult<Void> result = ActionResult.success();
        assertThat(result.getTraceId()).isEqualTo("t-1");
    }
}
