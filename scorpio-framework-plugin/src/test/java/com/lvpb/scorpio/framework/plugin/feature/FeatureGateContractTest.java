package com.lvpb.scorpio.framework.plugin.feature;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties.CheckMode;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 社区门禁关闭 ee.。STARTUP 快照在冻结后不再跟随原始门禁。
 */
class FeatureGateContractTest {

    @Test
    void communityClosesEnterpriseAndOpensTheRest() {
        CommunityFeatureGate gate = new CommunityFeatureGate();
        assertThat(gate.edition()).isEqualTo("community");
        assertThat(gate.isEnabled("ee.payroll")).isFalse();
        assertThat(gate.isEnabled("reports")).isTrue();
        assertThat(gate.isEnabled(null)).isTrue();
        assertThat(FeatureGateChecker.shouldRegister(gate, "ee.payroll", "job")).isFalse();
        assertThat(FeatureGateChecker.shouldRegister(gate, "reports", "job")).isTrue();
        assertThatThrownBy(() -> FeatureGateChecker.checkBeforeExecute(gate, "ee.payroll", "nightly"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_FEATURE_DISABLED);
    }

    @Test
    void startupSnapshotDoesNotFollowLaterGateChanges() {
        AtomicBoolean open = new AtomicBoolean(true);
        FeatureGate mutable = new FeatureGate() {
            @Override
            public boolean isEnabled(String featureCode) {
                return open.get();
            }

            @Override
            public String edition() {
                return "test";
            }
        };
        CheckingFeatureGate frozen = CheckingFeatureGate.freeze(mutable, Set.of("reports"));
        open.set(false);

        assertThat(frozen.isEnabled("reports")).isTrue();
        assertThat(frozen.isEnabled("other")).isFalse();
        assertThat(frozen.effective().isEnabled("reports")).isTrue();

        CheckingFeatureGate strict = new CheckingFeatureGate(mutable, CheckMode.STRICT, null);
        assertThat(strict.isEnabled("reports")).isFalse();
        open.set(true);
        assertThat(strict.isEnabled("reports")).isTrue();
    }
}
