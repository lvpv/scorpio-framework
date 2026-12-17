package com.lvpb.scorpio.framework.file.security;

import java.util.Objects;
import org.apache.tika.Tika;
import org.apache.tika.mime.MediaType;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 内容魔数嗅探（Apache Tika MimeTypes——不读文件名，防扩展名伪造）。
 *
 * @author lvpb
 * @since 2026-12-12
 */
public final class FileMagicDetector {

    /**
     * 无状态可复用（内部 DefaultDetector + 内置 tika-mimetypes）。
     */
    private static final Tika TIKA = new Tika();

    private FileMagicDetector() {
    }

    /**
     * 仅按字节头判 MIME（不传文件名——避免 Tika 用扩展名覆盖内容）。
     *
     * @param magicHeader 内容头（建议 ≥64B；更长有利于 OOXML 等）
     * @return MIME；空头或无法识别时返回 {@code application/octet-stream}
     */
    @NonNull
    public static String detectMime(byte @Nullable [] magicHeader) {
        if (Objects.isNull(magicHeader) || magicHeader.length == 0) {
            return MediaType.OCTET_STREAM.toString();
        }
        String mime = TIKA.detect(magicHeader);
        return (!StringUtils.hasText(mime) ? MediaType.OCTET_STREAM.toString() : mime);
    }
}
