package com.lvpb.scorpio.framework.file.security;

import cn.hutool.core.util.ObjectUtil;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 流式文件摘要（31 号 Q5 ③步/评审 P1-1——DigestInputStream 单趟流）。
 *
 * <p><b>单趟设计</b>：流经 DigestInputStream 包装——扫描器消费数据时摘要同步
 * 累积（Q9 单趟流契约的技术载体）；无扫描器时同一包装只算摘要——双形态统一。
 * 标准 MessageDigest 手写（hutool DigestUtil 在 hutool-crypto 我们不依赖——
 * 评审记录 7）。</p>
 *
 * @author lvpb
 */
public final class FileDigests {

    private FileDigests() {
    }

    /**
     * 摘要+字节计数的流式消费结果。
     *
     * @param sha256     十六进制摘要
     * @param size       总字节数
     * @param magicHeader 前 {@link #MAGIC_HEADER_SIZE} 字节（Tika 魔数嗅探头——Validator 消费）
     * @param content    全量内容缓存（上传写存储用——摘要消费后流不可重读，单趟结果即上传载荷）
     */
    public record DigestResult(String sha256, long size, byte[] magicHeader, byte[] content) {
    }

    /**
     * 魔数嗅探头长度（Tika 对部分格式需要超过 64B；与内容全量缓存并存，仅多拷一段头）。
     */
    static final int MAGIC_HEADER_SIZE = 8192;

    /**
     * 消费流并计算 SHA-256+size+魔数头（单趟——回调式消费）。
     *
     * @param stream 原始流
     * @param consumer 内容消费者（扫描器/存储写入——null=仅算摘要[md5 免疫态]）
     * @return 摘要结果
     * @throws IOException 流异常
     */
    public static DigestResult digest(InputStream stream, StreamConsumer consumer) throws IOException {
        MessageDigest digest = newSha256();
        DigestInputStream digestStream = new DigestInputStream(stream, digest);
        long size = 0;
        byte[] header = new byte[MAGIC_HEADER_SIZE];
        int headerFilled = 0;
        java.io.ByteArrayOutputStream content = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = digestStream.read(buffer)) != -1) {
            if (headerFilled < header.length) {
                int copy = Math.min(read, header.length - headerFilled);
                System.arraycopy(buffer, 0, header, headerFilled, copy);
                headerFilled += copy;
            }
            size += read;
            content.write(buffer, 0, read);
            if (ObjectUtil.isNotNull(consumer)) {
                consumer.accept(buffer, read);
            }
        }
        byte[] trimmedHeader = headerFilled == header.length ? header
                : java.util.Arrays.copyOf(header, headerFilled);
        return new DigestResult(HexFormat.of().formatHex(digest.digest()), size,
                trimmedHeader, content.toByteArray());
    }

    /**
     * 无消费者的纯摘要（独立文件校验场景——验证已有文件完整性）。
     *
     * @param stream 文件流
     * @return 摘要结果
     * @throws IOException 流异常
     */
    public static DigestResult digest(InputStream stream) throws IOException {
        return digest(stream, null);
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }

    /**
     * 流消费者（扫描器/存储写入的单趟回调——buffer 复用不可持有）。
     */
    @FunctionalInterface
    public interface StreamConsumer {

        /**
         * 消费一块数据。
         *
         * @param buffer 复用缓冲
         * @param length 有效长度
         */
        void accept(byte[] buffer, int length) throws IOException;
    }
}
