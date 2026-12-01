package com.lvpb.scorpio.framework.file.spi;

import com.lvpb.scorpio.framework.file.store.StorageConfig;

import java.io.InputStream;
import java.time.Duration;
import java.util.List;

/**
 * 对象存储 SPI（31 号 Q2——纯 objectKey 语义，六+三分片方法）。
 *
 * <p><b>四纪律</b>：参数只有 bucket/objectKey/stream（业务归属/元数据/可见性/
 * MultipartFile/FileMetadata 全挡在外——forge 双重耦合免疫）；返回零元数据；
 * 密钥 init 前已由 FileService 解密（实现层不落密钥日志）。</p>
 *
 * @author lvpb
 */
public interface ObjectStorage {

    /**
     * 存储类型标识（StorageConfig.storageType 路由键）。
     *
     * @return "local" / "s3"
     */
    String storageType();

    /**
     * 初始化（SDK 客户端构造——密钥已解密；按 configId 缓存复用）。
     *
     * @param config 存储配置
     */
    void init(StorageConfig config);

    /**
     * 上传对象（字节流+位置——零业务语义）。
     *
     * @param bucket      桶
     * @param objectKey   对象键
     * @param stream      内容流
     * @param size        字节数
     * @param contentType MIME
     */
    void upload(String bucket, String objectKey, InputStream stream, long size, String contentType);

    /**
     * 下载对象（流式读）。
     *
     * @param bucket    桶
     * @param objectKey 对象键
     * @return 内容流（调用方负责关闭）
     */
    InputStream download(String bucket, String objectKey);

    /**
     * 删除对象。
     *
     * @param bucket    桶
     * @param objectKey 对象键
     */
    void delete(String bucket, String objectKey);

    /**
     * 预签名 URL（S3 原生；local 不支持由 FileService 编排回落 HMAC 代理 URL——SPI 层抛异常）。
     *
     * @param bucket    桶
     * @param objectKey 对象键
     * @param ttl       有效期（FileService 已钳制 ≤1h）
     * @return 直连 URL
     */
    String presign(String bucket, String objectKey, Duration ttl);

    /**
     * 连接测试（管理端"测试配置"用）。
     *
     * @param config 存储配置
     * @return true 可达
     */
    boolean testConnection(StorageConfig config);

    /**
     * 是否支持原生预签名（local=false——FileService 编排层分流依据）。
     *
     * @return true 支持
     */
    default boolean supportsPresign() {
        return true;
    }

    // ==================== 分片三方法（Q7） ====================

    /**
     * 发起分片上传（S3 原生 initiate；local 生成 uploadId+建分片目录）。
     *
     * @return uploadId（存储侧或框架侧生成）
     */
    String initMultipart(String bucket, String objectKey);

    /**
     * 上传分片。
     *
     * @param uploadId   会话 ID
     * @param partNumber 分片序号（1 起）
     * @param part       分片流
     * @param partSize   分片字节数
     * @return 分片 ETag（complete 时需要——local 返回序号占位）
     */
    String uploadPart(String bucket, String objectKey, String uploadId,
                      int partNumber, InputStream part, long partSize);

    /**
     * 完成分片（S3 completeMultipart；local 流拼接+临时原子移动）。
     *
     * @param partETags 各分片 ETag（按序）
     */
    void completeMultipart(String bucket, String objectKey, String uploadId, List<String> partETags);

    /**
     * 放弃分片（S3 abortMultipart；local 删分片目录——即时清理）。
     */
    void abortMultipart(String bucket, String objectKey, String uploadId);
}
