package com.lvpb.scorpio.framework.plugin.version;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 版本范围只接受 AND 比较式。依赖图把环、缺失、冲突和核心版本不符分成不同原因。
 */
class PluginVersionContractTest {

    @Test
    void rejectsOrAndTrailingGarbage() {
        assertThatThrownBy(() -> VersionRange.parse(">=1.0.0 || <2.0.0"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED);
        assertThatThrownBy(() -> VersionRange.parse(">=1.0.0 <2.0.0 junk"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED);
    }

    @Test
    void matchesInclusiveLowerAndExclusiveUpper() {
        VersionRange range = VersionRange.parse(">=1.0.0 <2.0.0");
        assertThat(range.matches(SemVer.parse("1.0.0"))).isTrue();
        assertThat(range.matches(SemVer.parse("1.9.9"))).isTrue();
        assertThat(range.matches(SemVer.parse("0.9.9"))).isFalse();
        assertThat(range.matches(SemVer.parse("2.0.0"))).isFalse();
    }

    @Test
    void ordersDependenciesBeforeDependents() {
        PluginDescriptor base = plugin("base", ">=1.0.0", List.of(), List.of());
        PluginDescriptor app = plugin("app", ">=1.0.0", List.of("base"), List.of());
        assertThat(DependencyResolver.resolve("1.2.0", List.of(app, base)))
                .extracting(PluginDescriptor::id)
                .containsExactly("base", "app");
    }

    @Test
    void rejectsCycleMissingConflictAndIncompatibleCore() {
        PluginDescriptor left = plugin("left", ">=1.0.0", List.of("right"), List.of());
        PluginDescriptor right = plugin("right", ">=1.0.0", List.of("left"), List.of());
        assertReason(() -> DependencyResolver.resolve("1.0.0", List.of(left, right)),
                PluginReason.PLUGIN_DEPENDENCY_INVALID);

        PluginDescriptor lonely = plugin("lonely", ">=1.0.0", List.of("missing"), List.of());
        assertReason(() -> DependencyResolver.resolve("1.0.0", List.of(lonely)),
                PluginReason.PLUGIN_DEPENDENCY_INVALID);

        PluginDescriptor one = plugin("one", ">=1.0.0", List.of(), List.of("two"));
        PluginDescriptor two = plugin("two", ">=1.0.0", List.of(), List.of());
        assertReason(() -> DependencyResolver.resolve("1.0.0", List.of(one, two)),
                PluginReason.PLUGIN_CONFLICT);

        PluginDescriptor ahead = plugin("ahead", ">=9.0.0", List.of(), List.of());
        assertReason(() -> DependencyResolver.resolve("1.0.0", List.of(ahead)),
                PluginReason.PLUGIN_CORE_INCOMPATIBLE);

        assertReason(() -> DependencyResolver.resolve("1.0.0", List.of(
                plugin("dup", ">=1.0.0", List.of(), List.of()),
                plugin("dup", ">=1.0.0", List.of(), List.of()))),
                PluginReason.PLUGIN_DEPENDENCY_INVALID);
    }

    private static void assertReason(Runnable action, PluginReason reason) {
        assertThatThrownBy(action::run)
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(reason);
    }

    private static PluginDescriptor plugin(String id, String requiresCore, List<String> requires, List<String> conflicts) {
        return new PluginDescriptor(id, id, "1.0.0", "community", requiresCore,
                requires, conflicts, List.of(), "IN_PROCESS", null, null, null, "scorpio", null);
    }
}
