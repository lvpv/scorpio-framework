package com.lvpb.scorpio.framework.plugin.runtime;

import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorReader;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorValidator;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * 只从 {@code *.jar} 读取 {@code META-INF/scorpio-plugin.json}。松散 json 不参与发现。
 *
 * @author lvpb
 * @since 2026-12-15
 */
@Slf4j
public final class PluginJarDiscovery {

    private PluginJarDiscovery() {
    }

    /**
     * @param jar    插件包
     * @param descriptor 已校验描述
     */
    public record DiscoveredPlugin(Path jar, PluginDescriptor descriptor) {
    }

    /**
     * @param directory 插件目录
     * @return 成功读取的插件；坏包跳过并记日志
     */
    public static List<DiscoveredPlugin> scan(Path directory) {
        if (Objects.isNull(directory) || !Files.isDirectory(directory)) {
            return List.of();
        }
        List<DiscoveredPlugin> found = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .forEach(path -> {
                        try {
                            read(path).ifPresent(found::add);
                        } catch (RuntimeException ex) {
                            log.warn("[scorpio][plugin] 跳过插件包 {}: {}", path.getFileName(), ex.getMessage());
                        }
                    });
        } catch (IOException ex) {
            log.warn("[scorpio][plugin] 插件目录不可读 {}: {}", directory, ex.getMessage());
        }
        return List.copyOf(found);
    }

    /**
     * @param jar 插件包
     * @return 描述；没有标准入口时为空
     */
    public static java.util.Optional<DiscoveredPlugin> read(Path jar) {
        try (JarFile file = new JarFile(jar.toFile())) {
            JarEntry entry = file.getJarEntry(PluginConstants.DESCRIPTOR_PATH);
            if (Objects.isNull(entry)) {
                log.warn("[scorpio][plugin] jar 缺少 {}: {}", PluginConstants.DESCRIPTOR_PATH, jar.getFileName());
                return java.util.Optional.empty();
            }
            String json;
            try (InputStream input = file.getInputStream(entry)) {
                json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            PluginDescriptor descriptor = PluginDescriptorReader.read(json);
            PluginDescriptorValidator.validate(descriptor);
            return java.util.Optional.of(new DiscoveredPlugin(jar, descriptor));
        } catch (IOException ex) {
            throw new com.lvpb.scorpio.framework.core.exception.FrameworkException(
                    com.lvpb.scorpio.framework.plugin.exception.PluginReason.PLUGIN_RUNTIME_ERROR,
                    "插件包不可读: " + jar, ex);
        }
    }
}
