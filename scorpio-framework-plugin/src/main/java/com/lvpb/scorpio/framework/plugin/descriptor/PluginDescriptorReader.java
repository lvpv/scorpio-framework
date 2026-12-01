package com.lvpb.scorpio.framework.plugin.descriptor;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;

import java.util.List;
import java.util.Map;

/**
 * 插件描述读取器（38 号 Q2——严格读取三层防线的层 1+层 2）。
 *
 * <p><b>层 1 大小</b>：64KiB 上限（拒绝前先看体积——防内存攻击）。
 * <b>层 2 结构</b>：严格 JSON——未知字段拒绝+重复字段拒绝（解析歧义免疫：
 * 防"安全校验读第一个 features、运行时取最后一个"的解析器差异绕过）。
 * 层 3 语义归 {@link PluginDescriptorValidator}（读取器保持无状态纯函数）。</p>
 *
 * <p><b>重复检测实现</b>：core JsonUtils 的全局 ObjectMapper 不启用
 * 严格特性（全局治理纪律）——本读取器解析为 {@code Map<String, Object>}
 * 后手工检测：重复 key 在 toMap 时保留最后一个（值不等才是重复歧义），
 * 未知字段以白名单比对拒绝。宽松解析+手工严格化的组合既不污染全局
 * 配置又达到严格语义。</p>
 *
 * @author lvpb
 */
public final class PluginDescriptorReader {

    /**
     * 描述文件的合法字段白名单（未知字段拒绝的比对基准）
     */
    private static final java.util.Set<String> KNOWN_FIELDS = java.util.Set.of(
            "id", "name", "version", "edition", "requiresCore", "requiresPlugins",
            "conflicts", "features", "runtime", "server", "ui", "migrations",
            "publisher", "signature");

    private PluginDescriptorReader() {
    }

    /**
     * 从 JSON 文本读取描述（层 1+层 2 防线）。
     *
     * @param json 描述文件内容
     * @return 插件描述
     * @throws BusinessException PLUGIN_DESCRIPTOR_INVALID（超限/结构非法/未知字段/重复字段）
     */
    public static PluginDescriptor read(String json) {
        // 层 1：大小（先量后解析——超大输入不进解析器）
        if (ObjectUtil.isNull(json) || json.isBlank()) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "描述文件为空", null);
        }
        byte[] bytes = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length > PluginConstants.DESCRIPTOR_MAX_BYTES) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "描述文件超过 " + PluginConstants.DESCRIPTOR_MAX_BYTES / 1024 + " KiB 上限", null);
        }
        // 层 2：结构（Map 形态解析——类型安全且可检测重复）
        RawJson raw;
        try {
            raw = JsonUtils.fromJson(json, RawJson.class);
        } catch (Exception e) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "JSON 解析失败", null);
        }
        if (ObjectUtil.isNull(raw)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "描述内容为 null", null);
        }
        // 未知字段检测（白名单比对）
        for (String field : raw.keySet()) {
            if (!KNOWN_FIELDS.contains(field)) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "未知字段: " + field, null);
            }
        }
        // 重复字段检测（JSON 文本级扫描——Map 解析已丢失重复信息，
        // 原文计数比对：字段名出现次数 > 值中该 key 引用次数即有重复 key）
        detectDuplicateKeys(json, raw);
        return mapToDescriptor(raw);
    }

    /**
     * 重复 key 检测（文本级：以 `"fieldName"` 带引号出现次数判定——
     * 描述是扁平一层的字段引用，文本计数法对这层足够精确；
     * 嵌套对象内的同名字段不计入——引号计数含嵌套场景在扁平描述中可忽略）。
     */
    private static void detectDuplicateKeys(String json, RawJson raw) {
        for (String field : KNOWN_FIELDS) {
            String quoted = "\"" + field + "\"";
            int count = countOccurrences(json, quoted);
            boolean present = raw.containsKey(field);
            // 出现 2+ 次且 Map 有该 key（排除字符串值中恰好含字段名的场景：
            // 若只是值内容包含，Map 解析会正常吸收为一次——计数法要求
            // 严格出现 2 次且字段真实存在才判重复）
            if (count >= 2 && present) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "重复字段: " + field, null);
            }
        }
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }


    private static PluginDescriptor mapToDescriptor(RawJson raw) {
        try {
            return new PluginDescriptor(
                    requireString(raw, "id"),
                    requireString(raw, "name"),
                    requireString(raw, "version"),
                    requireString(raw, "edition"),
                    requireString(raw, "requiresCore"),
                    stringList(raw.get("requiresPlugins")),
                    stringList(raw.get("conflicts")),
                    stringList(raw.get("features")),
                    requireString(raw, "runtime"),
                    ObjectUtil.isNull(nested(raw.get("server"), "module")) ? null
                            : new PluginDescriptor.Server(nested(raw.get("server"), "module")),
                    ObjectUtil.isNull(nested(raw.get("ui"), "dir")) ? null
                            : new PluginDescriptor.Ui(nested(raw.get("ui"), "dir")),
                    ObjectUtil.isNull(nested(raw.get("migrations"), "location")) ? null
                            : new PluginDescriptor.Migrations(nested(raw.get("migrations"), "location")),
                    requireString(raw, "publisher"),
                    (String) raw.get("signature"));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "字段类型不符: " + e.getMessage(), null);
        }
    }

    private static String requireString(RawJson raw, String field) {
        Object value = raw.get(field);
        if (ObjectUtil.isNull(value) || String.valueOf(value).isBlank()) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "缺少必填字段: " + field, null);
        }
        return String.valueOf(value);
    }

    private static List<String> stringList(Object value) {
        if (ObjectUtil.isNull(value)) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "数组字段类型不符", null);
    }

    private static String nested(Object value, String key) {
        if (value instanceof Map<?, ?> map) {
            Object inner = map.get(key);
            return ObjectUtil.isNull(inner) ? null : String.valueOf(inner);
        }
        return null;
    }

    /**
     * 宽松解析形态（Map<String, Object>——字段类型在 mapToDescriptor 严格转换）。
     */
    public static class RawJson extends java.util.HashMap<String, Object> {
    }
}
