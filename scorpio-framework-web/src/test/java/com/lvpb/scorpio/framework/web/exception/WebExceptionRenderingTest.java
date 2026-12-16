package com.lvpb.scorpio.framework.web.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.CoreReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.NotLoginTypeCodes;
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

    @Test
    void mapSaTokenNotLoginUsesTypeCodes() {
        Throwable carrier = new TypedCarrier(NotLoginTypeCodes.TOKEN_TIMEOUT);
        WebExceptionRendering.AuthProtocolMapping mapped = WebExceptionRendering.mapSaTokenByClassName(
                "cn.dev33.satoken.exception.NotLoginException", carrier);
        assertThat(mapped).isNotNull();
        assertThat(mapped.httpStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(mapped.code()).isEqualTo(CoreExceptionCode.TOKEN_EXPIRED.code());
        assertThat(mapped.message()).isEqualTo(NotLoginTypeCodes.messageOf(NotLoginTypeCodes.TOKEN_TIMEOUT));
    }

    @Test
    void mapSaTokenPermissionIsForbidden() {
        WebExceptionRendering.AuthProtocolMapping mapped = WebExceptionRendering.mapSaTokenByClassName(
                "cn.dev33.satoken.exception.NotPermissionException", new RuntimeException("x"));
        assertThat(mapped).isNotNull();
        assertThat(mapped.httpStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        assertThat(mapped.code()).isEqualTo(CoreExceptionCode.FORBIDDEN.code());
    }

    @Test
    void mapOauth2ExceptionUnauthorized() {
        WebExceptionRendering.AuthProtocolMapping mapped = WebExceptionRendering.mapSaTokenByClassName(
                "cn.dev33.satoken.oauth2.exception.SaOAuth2Exception",
                new RuntimeException("bad_grant"));
        assertThat(mapped).isNotNull();
        assertThat(mapped.httpStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(mapped.message()).isEqualTo("bad_grant");
    }

    /** 仅提供 getType()，类名由测试传入伪装值。 */
    private static final class TypedCarrier extends RuntimeException {
        private final String type;

        private TypedCarrier(String type) {
            this.type = type;
        }

        @SuppressWarnings("unused")
        public String getType() {
            return type;
        }
    }
}
