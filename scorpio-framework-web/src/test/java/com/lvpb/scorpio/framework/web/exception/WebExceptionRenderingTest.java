package com.lvpb.scorpio.framework.web.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.CoreReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class WebExceptionRenderingTest {

    @Test
    void renderBusinessUsesCodeMessageAndOkStatus() {
        BusinessException ex = new BusinessException(CoreExceptionCode.INVALID_PARAM);
        ActionResult<Object> body = WebExceptionRendering.render(ex);
        assertThat(body.getCode()).isEqualTo(CoreExceptionCode.INVALID_PARAM.code());
        assertThat(WebExceptionRendering.httpStatusOf(ex)).isEqualTo(HttpStatus.OK);
    }

    @Test
    void renderFrameworkNeverInternalError() {
        FrameworkException ex = new FrameworkException(CoreReason.IP_REGION_LIBRARY_MISSING);
        ActionResult<Object> body = WebExceptionRendering.renderFramework(ex);
        assertThat(body.getCode()).isEqualTo(CoreExceptionCode.INVALID_PARAM.code());
        assertThat(body.getMessage()).contains("IP 归属地");
        assertThat(WebExceptionRendering.httpStatusOfFramework(ex))
                .isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    @Test
    void findBusinessExceptionUnwrapsCause() {
        BusinessException nested = new BusinessException(CoreExceptionCode.FORBIDDEN);
        RuntimeException wrap = new RuntimeException(nested);
        assertThat(WebExceptionRendering.findBusinessException(wrap)).isSameAs(nested);
    }
}
