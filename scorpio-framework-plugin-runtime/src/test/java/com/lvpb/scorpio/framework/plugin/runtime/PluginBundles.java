package com.lvpb.scorpio.framework.plugin.runtime;

import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.delivery.PackageDigests;
import com.lvpb.scorpio.framework.plugin.delivery.PackageSignatureVerifier;
import com.lvpb.scorpio.framework.plugin.delivery.PluginZipReader;
import com.lvpb.scorpio.framework.plugin.delivery.ZipStructure;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 测试用插件包。签名写回描述文件后仍能验过。
 */
final class PluginBundles {

    private PluginBundles() {
    }

    record Keys(String keyId, String privateKey, String publicKey) {
    }

    static Keys keys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
            KeyPair pair = generator.generateKeyPair();
            Base64.Encoder encoder = Base64.getEncoder();
            return new Keys("dev",
                    encoder.encodeToString(pair.getPrivate().getEncoded()),
                    encoder.encodeToString(pair.getPublic().getEncoded()));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    static String descriptor(String id, String basePackage, String runtime) {
        StringBuilder json = new StringBuilder();
        json.append("{\"id\":\"").append(id)
                .append("\",\"name\":\"").append(id)
                .append("\",\"version\":\"1.0.0\",\"edition\":\"community\",\"requiresCore\":\">=1.0.0\",\"runtime\":\"")
                .append(runtime).append('"');
        if (basePackage != null) {
            json.append(",\"server\":{\"basePackage\":\"").append(basePackage).append("\"}");
        }
        json.append(",\"publisher\":\"scorpio\"}");
        return json.toString();
    }

    static Path unsigned(Path directory, String fileName, String json) {
        try {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put(PluginConstants.DESCRIPTOR_PATH, json.getBytes(StandardCharsets.UTF_8));
            Path path = directory.resolve(fileName);
            Files.write(path, zip(entries));
            return path;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static Path signed(Path directory, String fileName, String json, Class<?> type, Keys keys) {
        try {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put(PluginConstants.DESCRIPTOR_PATH, json.getBytes(StandardCharsets.UTF_8));
            if (type != null) {
                entries.put(type.getName().replace('.', '/') + ".class", classBytes(type));
            }
            byte[] unsigned = zip(entries);
            ScorpioPluginProperties.PackageLimits limits = new ScorpioPluginProperties.PackageLimits();
            ZipStructure structure = PluginZipReader.read(unsigned, limits);
            String envelope = PackageDigests.sign(PackageDigests.of(structure, unsigned), keys.keyId(), keys.privateKey());
            String signedJson = json.substring(0, json.length() - 1) + ",\"signature\":\"" + envelope + "\"}";
            entries.put(PluginConstants.DESCRIPTOR_PATH, signedJson.getBytes(StandardCharsets.UTF_8));
            byte[] packed = zip(entries);
            ZipStructure packedStructure = PluginZipReader.read(packed, limits);
            if (!PackageSignatureVerifier.ED25519.verify(packedStructure, packed, envelope,
                    Map.of(keys.keyId(), keys.publicKey()))) {
                throw new IllegalStateException("签名写回后不能验过");
            }
            Path path = directory.resolve(fileName);
            Files.write(path, packed);
            return path;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static byte[] classBytes(Class<?> type) throws IOException {
        String resource = type.getName().replace('.', '/') + ".class";
        try (InputStream input = type.getClassLoader().getResourceAsStream(resource)) {
            if (input == null) {
                throw new IOException("找不到 " + resource);
            }
            return input.readAllBytes();
        }
    }

    private static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
