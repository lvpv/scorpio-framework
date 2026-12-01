package com.lvpb.scorpio.framework.test.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.FrameworkReason;
import com.lvpb.scorpio.framework.core.exception.ServerException;
import com.lvpb.scorpio.framework.core.spi.ScorpioSpiMissingException;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 异常分层：机制失败无 11 位码；业务/系统错误带 ExceptionCode。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class ExceptionLayerTests {

    /** BusinessException 暴露 11 位码与可选 data */
    @Test
    void businessExceptionCarriesCodeAndData() {
        BusinessException ex = new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED, "field");
        assertThat(ex.getCode()).isEqualTo(CoreExceptionCode.DATA_VALIDATION_FAILED.code());
        assertThat(ex.getData()).isEqualTo("field");
    }

    /** FrameworkException 只有 reason，无 getCode */
    @Test
    void frameworkExceptionHasReasonOnly() {
        FrameworkReason reason = new FrameworkReason() {
            @Override
            public String module() {
                return "core";
            }

            @Override
            public String reason() {
                return "DEMO";
            }

            @Override
            public String message() {
                return "demo fail";
            }
        };
        FrameworkException ex = new FrameworkException(reason);
        assertThat(ex.getReason().reason()).isEqualTo("DEMO");
        assertThat(ex.getMessage()).isEqualTo("demo fail");
    }

    /** SPI 缺失是 FrameworkException 子类 */
    @Test
    void spiMissingIsFrameworkException() {
        ScorpioSpiMissingException ex =
                new ScorpioSpiMissingException("scorpio-framework-auth", List.of(Runnable.class));
        assertThat(ex).isInstanceOf(FrameworkException.class);
        assertThat(ex.getReason().reason()).isEqualTo("SPI_MISSING");
        assertThat(ex.getMessage()).contains("Runnable");
    }

    /** ServerException 用于系统错误通道 */
    @Test
    void serverExceptionDefaultsToInternalError() {
        ServerException ex = new ServerException("boom");
        assertThat(ex.getCode()).isEqualTo(CoreExceptionCode.INTERNAL_ERROR.code());
    }
}
