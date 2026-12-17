package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 描述文件参与摘要时去掉 {@code signature}，使签发与验签看到同一份字节。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class DescriptorCanonical {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private DescriptorCanonical() {
    }

    /**
     * @param name    条目名
     * @param content 条目原文
     * @return 参与摘要的字节
     */
    public static byte[] forDigest(String name, byte[] content) {
        if (!PluginConstants.DESCRIPTOR_PATH.equals(name)) {
            return content;
        }
        try {
            JsonNode tree = MAPPER.readTree(content);
            if (tree instanceof ObjectNode object) {
                object.remove("signature");
            }
            return MAPPER.writeValueAsBytes(tree);
        } catch (RuntimeException ex) {
            throw new FrameworkException(PluginReason.PLUGIN_SIGNATURE_REJECTED, "描述文件无法参与签名", ex);
        }
    }
}
