package com.lvpb.scorpio.framework.outbound.security;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.FrameworkReason;
import com.lvpb.scorpio.framework.outbound.config.OutboundProfile;
import com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundAutoConfiguration;
import com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.outbound.policy.OutboundPolicyResolver;
import com.lvpb.scorpio.framework.outbound.policy.OutboundSceneControl;
import com.lvpb.scorpio.framework.outbound.policy.OutboundWhitelistRule;
import com.lvpb.scorpio.framework.outbound.policy.OutboundWhitelistSnapshot;
import com.lvpb.scorpio.framework.outbound.policy.OutboundWhitelistStore;
import com.lvpb.scorpio.framework.outbound.policy.YmlOutboundWhitelistStore;
import com.lvpb.scorpio.framework.outbound.resilience.OutboundResilienceGuard;
import com.lvpb.scorpio.framework.outbound.scene.OutboundSceneDefinition;
import com.lvpb.scorpio.framework.outbound.scene.OutboundSceneRegistry;
import com.lvpb.scorpio.framework.outbound.signer.ConfigOutboundSecretProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.net.InetAddress;
import java.net.SocketException;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * URL / IP / 档位 / 租户的纯函数契约，外加 strict 无策略源的启动失败。不连 Redis、不连数据库。
 */
class OutboundSecurityContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ScorpioOutboundAutoConfiguration.class));

    @BeforeEach
    void pinEmptyNicLookup() {
        // 契约测不依赖本机网卡；枚举失败会把一切判 BLOCKED，导致 flaky
        OutboundIpAddressClassifier.useNicLookup(Set::of);
    }

    @AfterEach
    void resetNicLookup() {
        OutboundIpAddressClassifier.resetNicLookup();
    }

    @Test
    void rejectsDangerousUrlsAndCanonicalizesIdn() {
        for (String raw : List.of(
                "",
                "   ",
                "ftp://example.com/",
                "https://user:pass@example.com/",
                "https://@example.com/",
                "https://example.com/#frag",
                "https://0x7f.0.0.1/",
                "https://2130706433/",
                "https://0177.0.0.1/",
                "https://127.0.1/",
                "https://[fe80::1%eth0]/",
                "https://%31%32%37.0.0.1/",
                "https://*.example.com/",
                "file:///etc/passwd",
                "https://example.com/a b")) {
            assertThatThrownBy(() -> OutboundUrlNormalizer.normalize(raw))
                    .as(raw)
                    .isInstanceOf(FrameworkException.class)
                    .extracting(OutboundSecurityContractTest::reasonOf)
                    .isEqualTo(OutboundReason.OUTBOUND_URL_INVALID);
        }

        OutboundUrlNormalizer.NormalizedTarget idn =
                OutboundUrlNormalizer.normalize("https://exämple.com/a");
        assertThat(idn.host()).isEqualTo("xn--exmple-cua.com");
        assertThat(idn.scheme()).isEqualTo("https");
        assertThat(idn.port()).isEqualTo(443);

        OutboundUrlNormalizer.NormalizedTarget idnPort =
                OutboundUrlNormalizer.normalize("https://exämple.com:8443/a");
        assertThat(idnPort.host()).isEqualTo("xn--exmple-cua.com");
        assertThat(idnPort.port()).isEqualTo(8443);

        OutboundUrlNormalizer.NormalizedTarget upper =
                OutboundUrlNormalizer.normalize("https://Example.COM/a");
        assertThat(upper.host()).isEqualTo("example.com");
        assertThat(OutboundUrlNormalizer.origin(upper)).isEqualTo("https://example.com");

        OutboundUrlNormalizer.NormalizedTarget ipv6 =
                OutboundUrlNormalizer.normalize("https://[2001:4860:4860::8888]:8443/a");
        assertThat(ipv6.host()).doesNotContain("[");
        assertThat(ipv6.host()).contains(":");
        assertThat(OutboundUrlNormalizer.authorityHost(ipv6.host()))
                .isEqualTo("[" + ipv6.host() + "]");
        assertThat(OutboundUrlNormalizer.origin(ipv6))
                .isEqualTo("https://[" + ipv6.host() + "]:8443");
        assertThat(OutboundUrlNormalizer.sameHost("2001:4860:4860::8888", ipv6.host())).isTrue();
        assertThat(OutboundUrlNormalizer.sameHost("Example.COM", "example.com")).isTrue();
        assertThat(OutboundUrlNormalizer.sameHost("evil.example", "example.com")).isFalse();
    }

    @Test
    void classifiesBlockedPrivateAndPublicAddresses() throws Exception {
        Map<String, OutboundIpAddressClassifier.AddressType> cases = new LinkedHashMap<>();
        cases.put("8.8.8.8", OutboundIpAddressClassifier.AddressType.PUBLIC);
        cases.put("1.1.1.1", OutboundIpAddressClassifier.AddressType.PUBLIC);
        cases.put("10.255.255.1", OutboundIpAddressClassifier.AddressType.PRIVATE);
        cases.put("172.16.0.1", OutboundIpAddressClassifier.AddressType.PRIVATE);
        cases.put("192.168.1.1", OutboundIpAddressClassifier.AddressType.PRIVATE);
        cases.put("127.0.0.1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("0.0.0.0", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("169.254.169.254", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("168.63.129.16", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("100.64.0.1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("192.0.2.1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("192.88.99.1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("198.18.0.1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("224.0.0.1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("2002::1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("2002:808:808::", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("64:ff9b::8.8.8.8", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("fd00:ec2::254", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("fc00::1", OutboundIpAddressClassifier.AddressType.PRIVATE);
        cases.put("fd12:3456::1", OutboundIpAddressClassifier.AddressType.PRIVATE);
        cases.put("4000::1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("2001:db8::1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("3fff::1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("::1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("fe80::1", OutboundIpAddressClassifier.AddressType.BLOCKED);
        cases.put("2001:4860:4860::8888", OutboundIpAddressClassifier.AddressType.PUBLIC);
        for (Map.Entry<String, OutboundIpAddressClassifier.AddressType> entry : cases.entrySet()) {
            assertThat(OutboundIpAddressClassifier.classify(InetAddress.getByName(entry.getKey())))
                    .as(entry.getKey())
                    .isEqualTo(entry.getValue());
        }
        assertThat(OutboundIpAddressClassifier.classify(mapped("127.0.0.1")))
                .isEqualTo(OutboundIpAddressClassifier.AddressType.BLOCKED);
        assertThat(OutboundIpAddressClassifier.classify(mapped("10.0.0.1")))
                .isEqualTo(OutboundIpAddressClassifier.AddressType.PRIVATE);
        assertThat(OutboundIpAddressClassifier.classify(mapped("8.8.8.8")))
                .isEqualTo(OutboundIpAddressClassifier.AddressType.PUBLIC);

        assertThatThrownBy(() -> OutboundIpAddressClassifier.resolveAndAssertNotBlocked("2002::1"))
                .isInstanceOf(FrameworkException.class)
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
    }

    @Test
    void localNicAndEnumerationFailureAreBlocked() throws Exception {
        InetAddress pinned = InetAddress.getByName("1.1.1.1");
        OutboundIpAddressClassifier.useNicLookup(() -> Set.of(pinned));
        assertThat(OutboundIpAddressClassifier.classify(InetAddress.getByName("1.1.1.1")))
                .isEqualTo(OutboundIpAddressClassifier.AddressType.BLOCKED);
        assertThat(OutboundIpAddressClassifier.classify(mapped("1.1.1.1")))
                .isEqualTo(OutboundIpAddressClassifier.AddressType.BLOCKED);

        OutboundIpAddressClassifier.useNicLookup(() -> {
            throw new SocketException("nic down");
        });
        assertThat(OutboundIpAddressClassifier.classify(InetAddress.getByName("8.8.8.8")))
                .isEqualTo(OutboundIpAddressClassifier.AddressType.BLOCKED);
        assertThatThrownBy(() -> OutboundIpAddressClassifier.resolveAndAssertNotBlocked("8.8.8.8"))
                .isInstanceOf(FrameworkException.class)
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
    }

    @Test
    void privateNeedsBuiltinSceneAndPlatformRule() {
        OutboundUrlNormalizer.NormalizedTarget target =
                OutboundUrlNormalizer.normalize("https://10.255.255.1/rpc");
        OutboundPolicyResolver allowed = resolver(OutboundProfile.STRICT, rule(
                1L, "PLATFORM", "JOB_RPC", "https", target.host(), 443, true, false));
        assertThat(allowed.validate("JOB_RPC", target, null).allowPrivate()).isTrue();

        OutboundPolicyResolver flow = resolver(OutboundProfile.PLATFORM, rule(
                1L, "PLATFORM", "FLOW_API", "https", target.host(), 443, true, false));
        assertThat(flow.validate("FLOW_API", target, null).allowPrivate()).isTrue();

        OutboundPolicyResolver webhook = resolver(OutboundProfile.STRICT, rule(
                1L, "PLATFORM", "JOB_WEBHOOK", "https", target.host(), 443, false, false));
        assertThatThrownBy(() -> webhook.validate("JOB_WEBHOOK", target, null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_PRIVATE_FORBIDDEN);

        assertThatThrownBy(() -> snapshot(rule(
                1L, "PLATFORM", "JOB_WEBHOOK", "https", target.host(), 443, true, false)))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_RULE_INVALID);

        OutboundPolicyResolver tenantRow = resolver(OutboundProfile.STRICT, rule(
                42L, "TENANT", "JOB_RPC", "https", target.host(), 443, false, false));
        assertThatThrownBy(() -> tenantRow.validate("JOB_RPC", target, 42L))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_PRIVATE_FORBIDDEN);

        OutboundUrlNormalizer.NormalizedTarget loopback =
                OutboundUrlNormalizer.normalize("https://127.0.0.1/");
        OutboundWhitelistSnapshot listed = snapshot(rule(
                1L, "PLATFORM", "JOB_RPC", "https", loopback.host(), 443, true, false));
        assertThat(listed.match("JOB_RPC", "https", loopback.host(), 443, null)).hasSize(1);
        assertThatThrownBy(() -> resolver(OutboundProfile.STRICT, rule(
                1L, "PLATFORM", "JOB_RPC", "https", loopback.host(), 443, true, false))
                .validate("JOB_RPC", loopback, null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
    }

    @Test
    void httpRequiresSceneAndRule() {
        OutboundUrlNormalizer.NormalizedTarget target =
                OutboundUrlNormalizer.normalize("http://1.1.1.1/hook");
        OutboundPolicyResolver allowed = resolver(OutboundProfile.STRICT, rule(
                1L, "PLATFORM", "JOB_RPC", "http", target.host(), 80, false, true));
        assertThat(allowed.validate("JOB_RPC", target, null).target().scheme()).isEqualTo("http");

        OutboundPolicyResolver sceneClosed = resolver(OutboundProfile.STRICT, rule(
                1L, "PLATFORM", "JOB_WEBHOOK", "http", target.host(), 80, false, true));
        assertThatThrownBy(() -> sceneClosed.validate("JOB_WEBHOOK", target, null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_HTTP_FORBIDDEN);

        OutboundPolicyResolver ruleClosed = resolver(OutboundProfile.STRICT, rule(
                1L, "PLATFORM", "JOB_RPC", "http", target.host(), 80, false, false));
        assertThatThrownBy(() -> ruleClosed.validate("JOB_RPC", target, null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_HTTP_FORBIDDEN);
    }

    @Test
    void tenantRowsDoNotLeak() {
        OutboundWhitelistRule platform = rule(
                1L, "PLATFORM", "EXTERNAL_CONNECTOR", "https", "1.1.1.1", 443, false, false);
        OutboundWhitelistRule tenantA = rule(
                42L, "TENANT", "EXTERNAL_CONNECTOR", "https", "8.8.8.8", 443, false, false);
        OutboundWhitelistRule tenantB = rule(
                7L, "TENANT", "EXTERNAL_CONNECTOR", "https", "9.9.9.9", 443, false, false);
        OutboundPolicyResolver resolver = resolver(OutboundProfile.PLATFORM, platform, tenantA, tenantB);

        OutboundUrlNormalizer.NormalizedTarget shared =
                OutboundUrlNormalizer.normalize("https://1.1.1.1/a");
        OutboundUrlNormalizer.NormalizedTarget onlyA =
                OutboundUrlNormalizer.normalize("https://8.8.8.8/a");
        OutboundUrlNormalizer.NormalizedTarget onlyB =
                OutboundUrlNormalizer.normalize("https://9.9.9.9/a");

        assertThat(resolver.validate("EXTERNAL_CONNECTOR", shared, null).target().host()).isEqualTo("1.1.1.1");
        assertThat(resolver.validate("EXTERNAL_CONNECTOR", shared, 42L).target().host()).isEqualTo("1.1.1.1");
        assertThat(resolver.validate("EXTERNAL_CONNECTOR", onlyA, 42L).target().host()).isEqualTo("8.8.8.8");
        assertThatThrownBy(() -> resolver.validate("EXTERNAL_CONNECTOR", onlyA, null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_NOT_WHITELISTED);
        assertThatThrownBy(() -> resolver.validate("EXTERNAL_CONNECTOR", onlyA, 7L))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_NOT_WHITELISTED);
        assertThat(resolver.validate("EXTERNAL_CONNECTOR", onlyB, 7L).target().host()).isEqualTo("9.9.9.9");
        assertThatThrownBy(() -> resolver.validate("EXTERNAL_CONNECTOR", onlyB, 42L))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_NOT_WHITELISTED);
    }

    @Test
    void publicProfileRejectsHttpAndPrivate() {
        OutboundPolicyResolver resolver = resolver(OutboundProfile.PUBLIC);
        assertThat(resolver.validate("JOB_WEBHOOK",
                OutboundUrlNormalizer.normalize("https://1.1.1.1/a"), null).allowPrivate()).isFalse();
        assertThatThrownBy(() -> resolver.validate("JOB_WEBHOOK",
                OutboundUrlNormalizer.normalize("http://1.1.1.1/a"), null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_HTTP_FORBIDDEN);
        assertThatThrownBy(() -> resolver.validate("JOB_RPC",
                OutboundUrlNormalizer.normalize("https://10.255.255.1/a"), null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_PRIVATE_FORBIDDEN);
        assertThatThrownBy(() -> resolver.validate("JOB_WEBHOOK",
                OutboundUrlNormalizer.normalize("https://127.0.0.1/"), null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
    }

    @Test
    void strictWithoutMatchIsDenied() {
        OutboundPolicyResolver resolver = resolver(OutboundProfile.STRICT);
        assertThatThrownBy(() -> resolver.validate("JOB_WEBHOOK",
                OutboundUrlNormalizer.normalize("https://1.1.1.1/"), null))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_NOT_WHITELISTED);
    }

    @Test
    void businessSceneCannotOpenPrivateCap() {
        assertThatThrownBy(() -> new OutboundSceneRegistry(List.of(scene("BIZ_PRIV", true))))
                .isInstanceOf(FrameworkException.class)
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_SCENE_PRIVATE_CAP);
        OutboundSceneRegistry registry = new OutboundSceneRegistry(List.of(scene("BIZ_OK", false)));
        assertThat(registry.definitionOf("BIZ_OK").allowPrivateByPlatformRule()).isFalse();
        assertThat(registry.definitionOf("JOB_RPC").allowPrivateByPlatformRule()).isTrue();
    }

    @Test
    void fpc1FailureRejectsAndPlaintextWarns() {
        ConfigOutboundSecretProvider missing = new ConfigOutboundSecretProvider(
                Map.of("JOB_WEBHOOK", "FPC1:AES:k:payload"), null, "app");
        assertThatThrownBy(() -> missing.secretOf("JOB_WEBHOOK"))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_SECRET_INVALID);

        Object boom = new Object() {
            @SuppressWarnings("unused")
            public String decrypt(String value) {
                throw new IllegalStateException("bad key");
            }
        };
        ConfigOutboundSecretProvider broken = new ConfigOutboundSecretProvider(
                Map.of("JOB_WEBHOOK", "FPC1:AES:k:payload"), boom, "app");
        assertThatThrownBy(() -> broken.secretOf("JOB_WEBHOOK"))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_SECRET_INVALID);

        ConfigOutboundSecretProvider plain = new ConfigOutboundSecretProvider(
                Map.of("JOB_WEBHOOK", "dev-secret"), null, "app");
        assertThat(plain.secretOf("JOB_WEBHOOK")).isEqualTo("dev-secret");
    }

    @Test
    void missingCircuitBreakerDoesNotBlockAcquire() {
        OutboundResilienceGuard guard = new OutboundResilienceGuard(null, null, 1);
        guard.acquire("JOB_WEBHOOK");
        guard.recordSuccess("JOB_WEBHOOK");
        guard.recordFailure("JOB_WEBHOOK");
        assertThatThrownBy(() -> guard.acquire("JOB_WEBHOOK"))
                .extracting(OutboundSecurityContractTest::reasonOf)
                .isEqualTo(OutboundReason.OUTBOUND_BULKHEAD_FULL);
        guard.release("JOB_WEBHOOK");
        guard.acquire("JOB_WEBHOOK");
        guard.release("JOB_WEBHOOK");
    }

    @Test
    void ymlRulesAreAStrategySource() {
        ScorpioOutboundProperties.RuleSpec spec = new ScorpioOutboundProperties.RuleSpec();
        spec.setScene("JOB_WEBHOOK");
        spec.setHost("Hooks.Example.COM");
        spec.setPort(443);
        YmlOutboundWhitelistStore store = new YmlOutboundWhitelistStore(List.of(spec));
        assertThat(store.listRules()).singleElement().satisfies(rule -> {
            assertThat(rule.host()).isEqualTo("hooks.example.com");
            assertThat(rule.scopeType()).isEqualTo("PLATFORM");
            assertThat(rule.portStart()).isEqualTo(443);
            assertThat(rule.portEnd()).isEqualTo(443);
        });
    }

    @Test
    void enabledDefaultsToStrictAndFailsWithoutSource() {
        assertThat(new ScorpioOutboundProperties().getProfile()).isEqualTo(OutboundProfile.STRICT);
        for (String profile : List.of("strict", "platform")) {
            runner.withPropertyValues(
                    "scorpio.outbound.enabled=true",
                    "scorpio.outbound.profile=" + profile,
                    "scorpio.outbound.snapshot.refresh-interval=0s"
            ).run(context -> {
                assertThat(context).hasFailed();
                assertThat(frameworkFailure(context.getStartupFailure()).getReason())
                        .isEqualTo(OutboundReason.OUTBOUND_STORE_REQUIRED);
            });
        }
        runner.withPropertyValues(
                "scorpio.outbound.enabled=true",
                "scorpio.outbound.snapshot.refresh-interval=0s"
        ).run(context -> {
            assertThat(context).hasFailed();
            assertThat(frameworkFailure(context.getStartupFailure()).getReason())
                    .isEqualTo(OutboundReason.OUTBOUND_STORE_REQUIRED);
        });
    }

    @Test
    void publicProfileStartsWithoutRules() {
        runner.withPropertyValues(
                "scorpio.outbound.enabled=true",
                "scorpio.outbound.profile=public",
                "scorpio.outbound.snapshot.refresh-interval=0s"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(OutboundWhitelistStore.class);
            assertThat(context.getBean(ScorpioOutboundProperties.class).getProfile())
                    .isEqualTo(OutboundProfile.PUBLIC);
        });
    }

    @Test
    void strictWithYmlRulesStarts() {
        runner.withPropertyValues(
                "scorpio.outbound.enabled=true",
                "scorpio.outbound.profile=strict",
                "scorpio.outbound.snapshot.refresh-interval=0s",
                "scorpio.outbound.rules[0].scene=JOB_WEBHOOK",
                "scorpio.outbound.rules[0].protocol=https",
                "scorpio.outbound.rules[0].host=hooks.example.com",
                "scorpio.outbound.rules[0].port=443"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(OutboundWhitelistStore.class)).isInstanceOf(YmlOutboundWhitelistStore.class);
            assertThat(context.getBean(OutboundWhitelistSnapshot.class).currentRules())
                    .singleElement()
                    .satisfies(rule -> {
                        assertThat(rule.scene()).isEqualTo("JOB_WEBHOOK");
                        assertThat(rule.host()).isEqualTo("hooks.example.com");
                        assertThat(rule.protocol()).isEqualTo("https");
                    });
        });
    }

    private static OutboundPolicyResolver resolver(OutboundProfile profile, OutboundWhitelistRule... rules) {
        ScorpioOutboundProperties properties = new ScorpioOutboundProperties();
        properties.setProfile(profile);
        return new OutboundPolicyResolver(snapshot(rules), properties, new OutboundSceneRegistry(List.of()));
    }

    private static OutboundWhitelistSnapshot snapshot(OutboundWhitelistRule... rules) {
        List<OutboundWhitelistRule> rows = Arrays.asList(rules);
        OutboundWhitelistSnapshot snapshot = new OutboundWhitelistSnapshot(new OutboundWhitelistStore() {
            @Override
            public List<OutboundWhitelistRule> listRules() {
                return rows;
            }

            @Override
            public List<OutboundSceneControl> listSceneControls() {
                return List.of();
            }
        }, null, Duration.ZERO);
        snapshot.reloadStrict();
        return snapshot;
    }

    private static OutboundWhitelistRule rule(Long tenantId, String scope, String scene, String protocol,
                                             String host, int port, boolean allowPrivate, boolean allowHttp) {
        return new OutboundWhitelistRule(tenantId, scope, scene, protocol, host, port, port,
                allowPrivate, allowHttp, true);
    }

    private static OutboundSceneDefinition scene(String code, boolean allowPrivate) {
        return new OutboundSceneDefinition() {
            @Override
            public String scene() {
                return code;
            }

            @Override
            public boolean allowPrivateByPlatformRule() {
                return allowPrivate;
            }
        };
    }

    private static InetAddress mapped(String ipv4) throws Exception {
        byte[] bytes = new byte[16];
        bytes[10] = (byte) 0xff;
        bytes[11] = (byte) 0xff;
        byte[] embedded = InetAddress.getByName(ipv4).getAddress();
        System.arraycopy(embedded, 0, bytes, 12, embedded.length);
        return InetAddress.getByAddress(bytes);
    }

    private static FrameworkReason reasonOf(Throwable throwable) {
        if (throwable instanceof FrameworkException framework) {
            return framework.getReason();
        }
        throw new AssertionError(throwable);
    }

    private static FrameworkException frameworkFailure(Throwable throwable) {
        FrameworkException found = null;
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof FrameworkException framework) {
                found = framework;
            }
            current = current.getCause();
        }
        if (found == null) {
            throw new AssertionError(throwable);
        }
        return found;
    }
}
