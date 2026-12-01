package com.lvpb.scorpio.example.genericoutbound;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient;
import com.lvpb.scorpio.framework.outbound.model.OutboundRequest;
import com.lvpb.scorpio.framework.outbound.scene.OutboundScene;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 outbound：回环地址被 SSRF 硬防线拒绝。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericOutboundIT {

    @Autowired
    private SecureOutboundClient outboundClient;

    /** 127.0.0.1 禁止出站 */
    @Test
    void loopbackTargetIsBlocked() {
        assertThatThrownBy(() -> outboundClient.execute(OutboundRequest.of(
                        OutboundScene.JOB_WEBHOOK.scene(),
                        "GET",
                        "http://127.0.0.1:9/health")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(CoreExceptionCode.FORBIDDEN.code());
    }
}
