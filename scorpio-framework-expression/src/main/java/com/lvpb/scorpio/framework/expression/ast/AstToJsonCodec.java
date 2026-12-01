package com.lvpb.scorpio.framework.expression.ast;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import tools.jackson.core.type.TypeReference;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AST 协议编解码器（35 号 Q2——前后端统一协议的序列化形态）。
 *
 * <p><b>判别器设计</b>：sealed 接口的 record 无天然多态类型信息（全局
 * ObjectMapper 不启用 default typing——core 治理纪律），本 Codec 以
 * {@code nodeKind} 判别字段自包装：序列化产出 {@code {nodeKind:"binary",
 * operator:"+", left:{...}, right:{...}}} 形态——前端编辑器按同款协议
 * 产出/消费（协议契约双方对齐，不依赖 Jackson 多态特性）。</p>
 *
 * @author lvpb
 */
public final class AstToJsonCodec {

    private AstToJsonCodec() {
    }

    /**
     * 序列化节点为协议 JSON。
     *
     * @param node AST 节点
     * @return JSON Map（可直接 JsonUtils.toJson 传输）
     */
    public static Map<String, Object> encode(AstNode node) {
        if (node instanceof AstNode.Literal(Object value1)) {
            return map("literal", "value", value1);
        }
        if (node instanceof AstNode.FieldRef(String fieldCode)) {
            return map("fieldRef", "fieldCode", fieldCode);
        }
        if (node instanceof AstNode.Unary(String operator, AstNode operand)) {
            Map<String, Object> result = map("unary", "operator", operator);
            result.put("operand", encode(operand));
            return result;
        }
        if (node instanceof AstNode.Binary(String operator, AstNode left, AstNode right)) {
            Map<String, Object> result = map("binary", "operator", operator);
            result.put("left", encode(left));
            result.put("right", encode(right));
            return result;
        }
        if (node instanceof AstNode.Conditional(AstNode condition, AstNode truePart, AstNode falsePart)) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("nodeKind", "conditional");
            result.put("condition", encode(condition));
            result.put("truePart", encode(truePart));
            result.put("falsePart", encode(falsePart));
            return result;
        }
        if (node instanceof AstNode.FunctionCall(String functionCode, List<AstNode> arguments)) {
            Map<String, Object> result = map("functionCall", "functionCode", functionCode);
            List<Object> args = new ArrayList<>();
            for (AstNode arg : arguments) {
                args.add(encode(arg));
            }
            result.put("arguments", args);
            return result;
        }
        if (node instanceof AstNode.ListLiteral(List<AstNode> elements1)) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("nodeKind", "listLiteral");
            List<Object> elements = new ArrayList<>();
            for (AstNode element : elements1) {
                elements.add(encode(element));
            }
            result.put("elements", elements);
            return result;
        }
        if (node instanceof AstNode.MapLiteral(Map<String, AstNode> entries1)) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("nodeKind", "mapLiteral");
            Map<String, Object> entries = new LinkedHashMap<>();
            entries1.forEach((key, value) -> entries.put(key, encode(value)));
            result.put("entries", entries);
            return result;
        }
        if (node instanceof AstNode.Lookup(String objectCode, String fieldCode, AstNode condition)) {
            Map<String, Object> result = map("lookup", "objectCode", objectCode);
            result.put("fieldCode", fieldCode);
            if (ObjectUtil.isNotNull(condition)) {
                result.put("condition", encode(condition));
            }
            return result;
        }
        if (node instanceof AstNode.Aggregate(String relationCode, String fieldCode, String aggregateFn)) {
            Map<String, Object> result = map("aggregate", "relationCode", relationCode);
            result.put("fieldCode", fieldCode);
            result.put("aggregateFn", aggregateFn);
            return result;
        }
        throw new IllegalArgumentException("未知 AST 节点形态: " + node.getClass().getSimpleName());
    }

    /**
     * 从协议 JSON 还原节点。
     *
     * @param json 协议 JSON 文本
     * @return AST 节点
     */
    public static AstNode decode(String json) {
        Map<String, Object> raw = JsonUtils.fromJson(json, new TypeReference<>() {
        });
        if (ObjectUtil.isNull(raw)) {
            throw new IllegalArgumentException("AST JSON 为空");
        }
        return decodeNode(raw);
    }

    @SuppressWarnings("unchecked")
    private static AstNode decodeNode(Map<String, Object> raw) {
        String kind = String.valueOf(raw.get("nodeKind"));
        return switch (kind) {
            case "literal" -> new AstNode.Literal(raw.get("value"));
            case "fieldRef" -> new AstNode.FieldRef(String.valueOf(raw.get("fieldCode")));
            case "unary" -> new AstNode.Unary(String.valueOf(raw.get("operator")),
                    decodeNode((Map<String, Object>) raw.get("operand")));
            case "binary" -> new AstNode.Binary(String.valueOf(raw.get("operator")),
                    decodeNode((Map<String, Object>) raw.get("left")),
                    decodeNode((Map<String, Object>) raw.get("right")));
            case "conditional" -> new AstNode.Conditional(
                    decodeNode((Map<String, Object>) raw.get("condition")),
                    decodeNode((Map<String, Object>) raw.get("truePart")),
                    decodeNode((Map<String, Object>) raw.get("falsePart")));
            case "functionCall" -> {
                List<AstNode> args = new ArrayList<>();
                for (Object arg : (List<Object>) raw.get("arguments")) {
                    args.add(decodeNode((Map<String, Object>) arg));
                }
                yield new AstNode.FunctionCall(String.valueOf(raw.get("functionCode")), args);
            }
            case "listLiteral" -> {
                List<AstNode> elements = new ArrayList<>();
                for (Object element : (List<Object>) raw.get("elements")) {
                    elements.add(decodeNode((Map<String, Object>) element));
                }
                yield new AstNode.ListLiteral(elements);
            }
            case "mapLiteral" -> {
                Map<String, AstNode> entries = new LinkedHashMap<>();
                ((Map<String, Object>) raw.get("entries")).forEach(
                        (key, value) -> entries.put(key, decodeNode((Map<String, Object>) value)));
                yield new AstNode.MapLiteral(entries);
            }
            case "lookup" -> new AstNode.Lookup(String.valueOf(raw.get("objectCode")),
                    String.valueOf(raw.get("fieldCode")),
                    ObjectUtil.isNull(raw.get("condition")) ? null
                            : decodeNode((Map<String, Object>) raw.get("condition")));
            case "aggregate" -> new AstNode.Aggregate(String.valueOf(raw.get("relationCode")),
                    String.valueOf(raw.get("fieldCode")),
                    String.valueOf(raw.get("aggregateFn")));
            default -> throw new IllegalArgumentException("未知 nodeKind: " + kind);
        };
    }

    private static Map<String, Object> map(String kind, String firstKey, Object firstValue) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("nodeKind", kind);
        result.put(firstKey, firstValue);
        return result;
    }
}
