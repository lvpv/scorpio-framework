package com.lvpb.scorpio.framework.sso.core;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SSO 未登录协议 JSON 单测。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class SsoNotLoginViewsTest {

    @Test
    void json_marksSsoNotLogin() {
        ActionResult<Map<String, Object>> body = SsoNotLoginViews.json();
        assertFalse(body.isSuccess());
        assertEquals(CoreExceptionCode.UNAUTHORIZED.code(), body.getCode());
        assertTrue(body.getMessage().contains("SSO"));
        assertEquals(Boolean.TRUE, body.getData().get(SsoNotLoginViews.DATA_FLAG));
    }
}
