package com.lvpb.scorpio.framework.core.spi;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.FrameworkReason;
import java.io.Serial;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Getter;
import org.jspecify.annotations.NonNull;

/**
 * 必需 SPI 缺失（S-Fail，启动失败）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
public class ScorpioSpiMissingException extends FrameworkException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String module;
    private final List<Class<?>> missing;

    public ScorpioSpiMissingException(@NonNull String module, @NonNull List<Class<?>> missing) {
        super(new SpiMissingReason(module, missing), buildMessage(module, missing));
        this.module = module;
        this.missing = List.copyOf(missing);
    }

    private static String buildMessage(String module, List<Class<?>> missing) {
        String contracts = missing.stream().map(Class::getName).collect(Collectors.joining(", "));
        return "模块 " + module + " 缺少必需 SPI：" + contracts
                + "。处理：1.实现并注册 Bean  2.关闭模块 enabled=false";
    }

    private record SpiMissingReason(String module, List<Class<?>> missing) implements FrameworkReason {
        @Override
        public String module() {
            return module.startsWith("scorpio-framework-")
                    ? module.substring("scorpio-framework-".length())
                    : module;
        }

        @Override
        public String reason() {
            return "SPI_MISSING";
        }

        @Override
        public String message() {
            return buildMessage(module, missing);
        }
    }
}
