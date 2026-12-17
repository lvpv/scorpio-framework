package com.lvpb.scorpio.framework.file.security;

import java.nio.file.Path;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.apache.tika.mime.MediaType;
import org.apache.tika.mime.MimeType;
import org.apache.tika.mime.MimeTypeException;
import org.apache.tika.mime.MimeTypes;
import org.springframework.util.StringUtils;

/**
 * 文件校验器（①步——basename/扩展名/MIME/魔数/大小五防线）。
 *
 * <p><b>魔数嗅探</b>：Apache Tika（{@link FileMagicDetector}）按内容判 MIME——
 * 修"改后缀绕过"坑；扩展名↔MIME 一致性。黑名单恒生效不可配置关闭。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class FileValidator {

    /**
     * zip 容器族扩展名（Tika 对 OOXML/ODF 等常先报 {@code application/zip}）。
     */
    private static final Set<String> ZIP_CONTAINER_EXTS = Set.of(
            "xlsx", "xlsm", "xltx", "xltm", "xlsb",
            "docx", "dotx", "docm",
            "pptx", "potx", "ppsx", "pptm",
            "ods", "odt", "odp",
            "jar", "war", "ear", "apk", "apks",
            "epub", "kmz", "zip");

    /**
     * Apple UDIF 等盘镜像：内容头常被识别为压缩流而非 diskimage。
     */
    private static final Set<String> DMG_COMPAT_MIMES = Set.of(
            "application/x-apple-diskimage",
            "application/x-bzip2",
            "application/gzip",
            "application/zlib",
            "application/zip",
            "application/x-xz",
            "application/x-7z-compressed");

    private static final Set<String> ZIP_COMPAT_MIMES = Set.of(
            "application/zip",
            "application/x-zip-compressed",
            "application/x-tika-ooxml",
            "application/java-archive");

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
        if ((!StringUtils.hasText(originalName)) || originalName.length() > 255) {
            throw new FrameworkException(FileReason.FILE_NAME_INVALID);
        }
        // basename 剥离（跨平台分隔符——../、/、\ 全处理；勿用 Path.of：空字节等非法名会抛 NIO 异常）
        String normalized = originalName.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String basename = slash < 0 ? normalized : normalized.substring(slash + 1);
        // 空文件名 / `.` / `..` / 再含分隔符残余——拒
        if ((!StringUtils.hasText(basename)) || ".".equals(basename) || "..".equals(basename)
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
     * 校验类型（扩展名白名单 + 危险黑名单 + 内容 MIME↔扩展名一致性）。
     *
     * @param basename     安全文件名
     * @param declaredMime 声明 MIME（MultipartFile.getContentType——可被伪造仅参考）
     * @param magicHeader  内容头（Tika 嗅探——FileService 读流前段）
     * @return 归一化扩展名（小写无点）
     */
    public String validateType(String basename, String declaredMime, byte[] magicHeader) {
        String extension = (Objects.isNull((basename)) ? null : ((basename).contains(".") ? (basename).substring((basename).lastIndexOf(".") + (".").length()) : "")).toLowerCase(Locale.ROOT);
        // 危险黑名单恒生效（allow-all 也不能关）
        if ((StringUtils.hasText(extension)) && properties.getDangerousTypes().contains(extension)) {
            throw new FrameworkException(FileReason.FILE_TYPE_FORBIDDEN);
        }
        if (properties.isAllowAllTypes()) {
            return (Objects.isNull(extension) ? "" : extension);
        }
        List<String> allowed = properties.getAllowedTypes();
        if ((!StringUtils.hasText(extension))) {
            if (!allowed.isEmpty()) {
                throw new FrameworkException(FileReason.FILE_TYPE_FORBIDDEN);
            }
            return "";
        }
        if (!allowed.isEmpty() && !allowed.contains(extension)) {
            throw new FrameworkException(FileReason.FILE_TYPE_FORBIDDEN);
        }
        // 内容 MIME↔扩展名一致（改名绕过免疫——jpg 内容改 .png 后缀拒）
        if (Objects.nonNull(magicHeader) && magicHeader.length > 0) {
            String detectedMime = FileMagicDetector.detectMime(magicHeader);
            if (!isConsistent(extension, detectedMime)) {
                throw new FrameworkException(FileReason.FILE_TYPE_MISMATCH,
                        "文件内容与声明类型不符（内容识别为 " + detectedMime
                                + "，扩展名为 " + extension + "）");
            }
        }
        return extension;
    }

    /**
     * 校验大小（防呆线——governance 关闭时仍然生效）。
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
     * 扩展名↔内容 MIME 一致性。
     *
     * <p>无法识别（octet-stream）放行；否则优先族映射，再回落 Tika 注册表扩展名。</p>
     */
    private boolean isConsistent(String extension, String mime) {
        if ((!StringUtils.hasText(mime)) || MediaType.OCTET_STREAM.toString().equalsIgnoreCase(mime)) {
            return true;
        }
        String normalized = mime.toLowerCase(Locale.ROOT);
        if (ZIP_CONTAINER_EXTS.contains(extension) && ZIP_COMPAT_MIMES.contains(normalized)) {
            return true;
        }
        if ("dmg".equals(extension) && DMG_COMPAT_MIMES.contains(normalized)) {
            return true;
        }
        if (("jpg".equals(extension) || "jpeg".equals(extension))
                && "image/jpeg".equals(normalized)) {
            return true;
        }
        if ("htm".equals(extension) && "text/html".equals(normalized)) {
            return true;
        }
        if ("tif".equals(extension) && "image/tiff".equals(normalized)) {
            return true;
        }
        if (("mpg".equals(extension) || "mpeg".equals(extension))
                && ("video/mpeg".equals(normalized) || "video/mp2t".equals(normalized))) {
            return true;
        }
        return mimeRegistersExtension(normalized, extension);
    }

    /**
     * Tika 内置 MIME 表是否登记了该扩展名。
     */
    private static boolean mimeRegistersExtension(String mime, String extension) {
        try {
            MimeType mimeType = MimeTypes.getDefaultMimeTypes().forName(mime);
            String dotted = "." + extension;
            for (String registered : mimeType.getExtensions()) {
                if (dotted.equalsIgnoreCase(registered)) {
                    return true;
                }
            }
        } catch (MimeTypeException ignored) {
            // 未知 MIME——保守不放行（上层已过滤 octet-stream）
        }
        return false;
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
