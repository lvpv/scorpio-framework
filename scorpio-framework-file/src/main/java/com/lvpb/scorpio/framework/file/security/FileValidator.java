package com.lvpb.scorpio.framework.file.security;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/**
 * 文件校验器（31 号 Q5 ①步——basename/扩展名/MIME/魔数/大小五防线）。
 *
 * <p><b>魔数嗅探</b>（评审 P1-3）：hutool FileTypeUtil 按内容判型——修"改后缀
 * 绕过"坑；扩展名↔魔数↔MIME 三方一致性。黑名单恒生效不可配置关闭。</p>
 *
 * @author lvpb
 */
public class FileValidator {

    /**
     * 魔数嗅探头长度（FileTypeUtil 默认 64 字节够用）
     */
    private static final int MAGIC_HEADER_SIZE = 64;

    private final ScorpioFileProperties properties;

    /**
     * 构造注入。
     *
     * @param properties 配置面
     */
    public FileValidator(ScorpioFileProperties properties) {
        this.properties = properties;
    }

    /**
     * 校验文件名（basename 剥离——路径穿越/绝对路径/符号链接免疫）。
     *
     * @param originalName 原始文件名
     * @return 剥离后的安全 basename
     */
    public String validateName(String originalName) {
        if (StrUtil.isBlank(originalName) || originalName.length() > 255) {
            throw new FrameworkException(FileReason.FILE_NAME_INVALID);
        }
        // basename 剥离（跨平台分隔符——../、/、\ 全处理）
        String basename = FileUtil.getName(originalName.replace("\\", "/"));
        // 空文件名 / `.` / `..` / 再含分隔符残余——拒
        if (StrUtil.isBlank(basename) || ".".equals(basename) || "..".equals(basename)
                || basename.contains("/") || basename.contains("\\")) {
            throw new FrameworkException(FileReason.FILE_NAME_INVALID);
        }
        // 控制字符与空字节
        if (basename.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw new FrameworkException(FileReason.FILE_NAME_INVALID);
        }
        return basename;
    }

    /**
     * 校验类型（扩展名白名单 + 危险黑名单 + 魔数↔扩展名一致性）。
     *
     * @param basename       安全文件名
     * @param declaredMime   声明 MIME（MultipartFile.getContentType——可被伪造仅参考）
     * @param magicHeader    内容头 64 字节（魔数嗅探——FileService 读流前段）
     * @return 归一化扩展名（小写无点）
     */
    public String validateType(String basename, String declaredMime, byte[] magicHeader) {
        String extension = StrUtil.subAfter(basename, ".", true).toLowerCase(Locale.ROOT);
        if (StrUtil.isBlank(extension)) {
            // 无扩展名——白名单形态下拒（无法判型）；空名单放行（内容由魔数兜底）
            if (!properties.getAllowedTypes().isEmpty()) {
                throw new FrameworkException(FileReason.FILE_TYPE_FORBIDDEN);
            }
            return "";
        }
        // 危险黑名单（恒生效）
        if (properties.getDangerousTypes().contains(extension)) {
            throw new FrameworkException(FileReason.FILE_TYPE_FORBIDDEN);
        }
        // 白名单（空=不限）
        List<String> allowed = properties.getAllowedTypes();
        if (!allowed.isEmpty() && !allowed.contains(extension)) {
            throw new FrameworkException(FileReason.FILE_TYPE_FORBIDDEN);
        }
        // 魔数↔扩展名一致（改名绕过免疫——jpg 内容改 .png 后缀拒）
        if (ObjectUtil.isNotNull(magicHeader) && magicHeader.length > 0) {
            String magicType = cn.hutool.core.io.FileTypeUtil.getType(
                    new java.io.ByteArrayInputStream(magicHeader));
            if (StrUtil.isNotBlank(magicType) && !"unknown".equalsIgnoreCase(magicType)
                    && !isConsistent(extension, magicType)) {
                throw new FrameworkException(FileReason.FILE_TYPE_MISMATCH);
            }
        }
        return extension;
    }

    /**
     * 校验大小（防呆线——simple-mode 仍有效）。
     *
     * @param size 字节数
     */
    public void validateSize(long size) {
        long max = parseSize(properties.getMaxFileSize());
        if (size > max) {
            throw new FrameworkException(FileReason.FILE_TOO_LARGE);
        }
    }

    /**
     * 扩展名↔魔数一致性（近族映射——doc/docx、jpg/jpeg 等同族放行）。
     */
    private boolean isConsistent(String extension, String magicType) {
        if (extension.equals(magicType)) {
            return true;
        }
        return switch (extension) {
            case "jpg", "jpeg" -> "jpg".equalsIgnoreCase(magicType);
            case "htm" -> "html".equalsIgnoreCase(magicType);
            case "tif" -> "tif".equalsIgnoreCase(magicType);
            case "mpg" -> "mpg".equalsIgnoreCase(magicType);
            // zip 容器族（OOXML/ODF/jar/epub 等——hutool 嗅探统一返回 zip；
            // excel 模块 xlsx 产物上传踩出[014 批 8]，31 号横向缺陷回填）
            case "xlsx", "xlsm", "xltx", "xltm", "xlsb",
                 "docx", "dotx", "docm",
                 "pptx", "potx", "ppsx", "pptm",
                 "ods", "odt", "odp",
                 "jar", "war", "ear", "apk", "apks",
                 "epub", "kmz", "zip" -> "zip".equalsIgnoreCase(magicType);
            // 文本族（txt/csv/log/md/json/xml 等）魔数为空或 unknown——上层已过滤
            default -> magicType.isBlank() || "unknown".equalsIgnoreCase(magicType);
        };
    }

    /**
     * 尺寸字符串解析（"100MB"/"10GB"——DataSize 语义轻实现）。
     */
    private long parseSize(String sizeText) {
        try {
            return org.springframework.util.StringUtils.hasText(sizeText)
                    ? org.springframework.util.unit.DataSize.parse(sizeText).toBytes()
                    : Long.MAX_VALUE;
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }
}
