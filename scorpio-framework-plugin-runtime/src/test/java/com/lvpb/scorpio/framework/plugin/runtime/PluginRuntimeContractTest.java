package com.lvpb.scorpio.framework.plugin.runtime;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorReader;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.BeansException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 宿主契约：先验签、不把 DataSource 交给插件、失败不替换当前映射。
 */
class PluginRuntimeContractTest {

    @TempDir
    Path temp;

    private final PluginBundles.Keys keys = PluginBundles.keys();

    @Test
    void discoveryReadsOnlyJars() throws Exception {
        Files.writeString(temp.resolve("loose.json"), PluginBundles.descriptor("loose", "plugin.loose", "IN_PROCESS"));
        Path jar = PluginBundles.unsigned(temp, "bundle.jar",
                PluginBundles.descriptor("demo", "plugin.sample.ping", "IN_PROCESS"));
        Files.write(temp.resolve("broken.jar"), new byte[]{1, 2, 3});

        assertThat(PluginJarDiscovery.scan(temp))
                .extracting(found -> found.descriptor().id())
                .containsExactly("demo");
        assertThat(PluginJarDiscovery.read(jar).orElseThrow().descriptor().id()).isEqualTo("demo");
    }

    @Test
    void unsignedPackageIsRejectedBeforeItRuns() {
        Path jar = PluginBundles.unsigned(temp, "demo.jar",
                PluginBundles.descriptor("demo", "plugin.sample.ping", "IN_PROCESS"));
        PluginDescriptor descriptor = PluginDescriptorReader.read(
                PluginBundles.descriptor("demo", "plugin.sample.ping", "IN_PROCESS"));
        try (AnnotationConfigApplicationContext host = host()) {
            PluginRuntimeManager manager = manager(host, PluginApiCatalog.none());
            assertThatThrownBy(() -> manager.prepare(descriptor, jar))
                    .isInstanceOf(FrameworkException.class)
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(PluginReason.PLUGIN_SIGNATURE_REJECTED);
            assertThat(manager.size()).isZero();
            manager.shutdownAll();
        }
    }

    @Test
    void hyphenatedIdWithoutBasePackageIsRejected() {
        PluginDescriptor descriptor = PluginDescriptorReader.read(
                PluginBundles.descriptor("hr-attendance", null, "IN_PROCESS"));
        try (AnnotationConfigApplicationContext host = host()) {
            PluginRuntimeManager manager = manager(host, PluginApiCatalog.none());
            assertThatThrownBy(() -> manager.prepare(descriptor, temp.resolve("missing.jar")))
                    .isInstanceOf(FrameworkException.class)
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED);
            assertThat(manager.size()).isZero();
            manager.shutdownAll();
        }
    }

    @Test
    void prepareDoesNotReplaceAndFailedHealthKeepsThePreviousInstance() throws Exception {
        Path pingJar = PluginBundles.signed(temp, "ping.jar",
                PluginBundles.descriptor("demo", "plugin.sample.ping", "IN_PROCESS"),
                plugin.sample.ping.PingController.class, keys);
        Path sickJar = PluginBundles.signed(temp, "sick.jar",
                PluginBundles.descriptor("demo", "plugin.sample.sick", "IN_PROCESS"),
                plugin.sample.sick.SickProbe.class, keys);
        PluginDescriptor ping = PluginJarDiscovery.read(pingJar).orElseThrow().descriptor();
        PluginDescriptor sick = PluginJarDiscovery.read(sickJar).orElseThrow().descriptor();
        try (AnnotationConfigApplicationContext host = host()) {
            PluginRuntimeManager manager = manager(host, PluginApiCatalog.none());
            PluginRuntimeManager.PluginInstance prepared = manager.prepare(ping, pingJar);
            assertThat(manager.size()).isZero();
            prepared.shutdown();

            PluginRuntimeManager.PluginInstance current = manager.install(ping, pingJar);
            assertThat(current).isNotNull();
            assertThat(manager.size()).isEqualTo(1);
            assertThatThrownBy(() -> manager.install(sick, sickJar))
                    .isInstanceOf(FrameworkException.class)
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(PluginReason.PLUGIN_RUNTIME_ERROR);
            assertThat(manager.find("demo")).isSameAs(current);
            assertThat(current.context().isActive()).isTrue();
            manager.shutdownAll();
        }
    }

    @Test
    void emptyScanDoesNotBecomeRunning() {
        Path jar = PluginBundles.signed(temp, "none.jar",
                PluginBundles.descriptor("none", "plugin.sample.none", "IN_PROCESS"), null, keys);
        PluginDescriptor descriptor = PluginJarDiscovery.read(jar).orElseThrow().descriptor();
        try (AnnotationConfigApplicationContext host = host()) {
            PluginRuntimeManager manager = manager(host, PluginApiCatalog.none());
            assertThatThrownBy(() -> manager.install(descriptor, jar))
                    .isInstanceOf(FrameworkException.class)
                    .hasMessageContaining("空扫描")
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(PluginReason.PLUGIN_RUNTIME_ERROR);
            assertThat(manager.size()).isZero();
            manager.shutdownAll();
        }
    }

    @Test
    void parentCatalogNeverExposesDataSource() {
        DataSource dataSource = dataSource();
        try (AnnotationConfigApplicationContext host = new AnnotationConfigApplicationContext()) {
            host.registerBean("dataSource", DataSource.class, () -> dataSource);
            host.refresh();
            assertThat(PluginApiCatalog.of(DataSource.class).exposes(DataSource.class)).isFalse();
            assertThatThrownBy(() -> PluginParentBeans.filter(host, PluginApiCatalog.of(DataSource.class))
                    .getBean(DataSource.class))
                    .isInstanceOf(BeansException.class);

            Path jar = PluginBundles.signed(temp, "ds.jar",
                    PluginBundles.descriptor("needs", "plugin.sample.ds", "IN_PROCESS"),
                    plugin.sample.ds.NeedsDataSource.class, keys);
            PluginDescriptor descriptor = PluginJarDiscovery.read(jar).orElseThrow().descriptor();
            for (PluginApiCatalog catalog : new PluginApiCatalog[]{
                    PluginApiCatalog.none(), PluginApiCatalog.of(DataSource.class)}) {
                PluginRuntimeManager manager = manager(host, catalog);
                assertThatThrownBy(() -> manager.install(descriptor, jar))
                        .isInstanceOf(FrameworkException.class)
                        .hasMessageContaining("DataSource")
                        .extracting(ex -> ((FrameworkException) ex).getReason())
                        .isEqualTo(PluginReason.PLUGIN_RUNTIME_ERROR);
                assertThat(manager.size()).isZero();
                manager.shutdownAll();
            }
        }
    }

    @Test
    void pluginRouteReachesControllerAndProcessModeDoesNotDispatch() throws Exception {
        Path jar = PluginBundles.signed(temp, "ping.jar",
                PluginBundles.descriptor("demo", "plugin.sample.ping", "IN_PROCESS"),
                plugin.sample.ping.PingController.class, keys);
        PluginDescriptor descriptor = PluginJarDiscovery.read(jar).orElseThrow().descriptor();
        PluginDescriptor process = PluginDescriptorReader.read(
                PluginBundles.descriptor("sidecar", "plugin.sample.ping", "PROCESS"));
        try (AnnotationConfigApplicationContext host = host()) {
            PluginRuntimeManager manager = manager(host, PluginApiCatalog.none());
            manager.install(descriptor, jar);
            assertThat(manager.install(process, temp.resolve("unused.jar"))).isNull();
            PluginHandlerMapping mapping = new PluginHandlerMapping(new PluginRequestRouter(manager));
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/plugin/demo/ping");
            HandlerExecutionChain chain = mapping.getHandler(request);
            assertThat(chain).isNotNull();
            HandlerMethod method = (HandlerMethod) chain.getHandler();
            assertThat(method.getBean().getClass().getClassLoader()).isInstanceOf(PluginClassLoader.class);
            assertThat(method.getMethod().invoke(method.getBean())).isEqualTo("pong");

            PluginRequestRouter.Route route = new PluginRequestRouter(manager).resolve("/plugin/sidecar/work");
            assertThat(route.processMode()).isTrue();
            assertThat(route.instance()).isNull();
            assertThat(mapping.getHandler(new MockHttpServletRequest("GET", "/plugin/sidecar/work"))).isNull();
            manager.shutdownAll();
        }
    }

    private AnnotationConfigApplicationContext host() {
        AnnotationConfigApplicationContext host = new AnnotationConfigApplicationContext();
        host.refresh();
        return host;
    }

    private PluginRuntimeManager manager(AnnotationConfigApplicationContext host, PluginApiCatalog catalog) {
        return new PluginRuntimeManager(host, catalog, null,
                Map.of(keys.keyId(), keys.publicKey()),
                new com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties.PackageLimits(),
                Duration.ofSeconds(2), Duration.ofMillis(20));
    }

    private static DataSource dataSource() {
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class}, (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "toString" -> "dataSource";
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> null;
                        };
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
