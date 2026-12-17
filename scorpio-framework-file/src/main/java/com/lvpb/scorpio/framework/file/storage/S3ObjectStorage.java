package com.lvpb.scorpio.framework.file.storage;

import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * S3 兼容对象存储（AWS SDK v2；S3/MinIO/RustFS 共用适配器）。
 *
 * <p><b>endpoint 语义</b>：自定义 endpoint（MinIO/RustFS）用 endpointOverride +
 * path-style；AWS 原生走 region。密钥 init 前已由 FileService 解密（FPC1）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class S3ObjectStorage implements ObjectStorage {

    private S3Client client;
    private String resolvedEndpoint;
    private Region region;
    private boolean useHttps;
    private String accessKey;
    private String secretKey;

    /**
     * 返回存储类型。
     *
     * @return 文本
     */
    @Override
    public String storageType() {
        return StorageConfig.TYPE_S3;
    }

    /**
     * init。
     *
     * @param config 配置
     */
    @Override
    public void init(StorageConfig config) {
        this.region = Region.of((!StringUtils.hasText(config.region()) ? "us-east-1" : config.region()));
        this.resolvedEndpoint = config.endpoint();
        this.useHttps = config.useHttps();
        this.accessKey = (Objects.isNull(config.accessKey()) ? "" : config.accessKey());
        this.secretKey = (Objects.isNull(config.secretKeyCipher()) ? "" : config.secretKeyCipher());
        var builder = S3Client.builder()
                .region(region)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(
                                accessKey,
                                secretKey)))
                .httpClientBuilder(software.amazon.awssdk.http.apache.ApacheHttpClient.builder());
        if ((StringUtils.hasText(resolvedEndpoint))) {
            // S3 兼容（MinIO/RustFS）——endpointOverride + path-style 访问
            builder = builder.endpointOverride(URI.create(
                    (config.useHttps() ? "https://" : "http://") + resolvedEndpoint))
                    .forcePathStyle(true);
        }
        this.client = builder.build();
    }

    /**
     * 上传。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param stream 流
     * @param size 大小
     * @param contentType 内容类型
     */
    @Override
    public void upload(String bucket, String objectKey, InputStream stream, long size, String contentType) {
        client.putObject(PutObjectRequest.builder()
                        .bucket(bucket).key(objectKey)
                        .contentType((Objects.isNull(contentType) ? "" : contentType))
                        .build(),
                RequestBody.fromInputStream(stream, size));
    }

    /**
     * 返回下载。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @return 结果
     */
    @Override
    public InputStream download(String bucket, String objectKey) {
        return client.getObject(GetObjectRequest.builder().bucket(bucket).key(objectKey).build());
    }

    /**
     * 删除。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     */
    @Override
    public void delete(String bucket, String objectKey) {
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(objectKey).build());
    }

    /**
     * 生成预签名地址。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param ttl 存活时间
     * @return 文本
     */
    @Override
    public String presign(String bucket, String objectKey, Duration ttl) {
        try (S3Presigner presigner = buildPresigner()) {
            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(ttl)
                    .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(objectKey).build())
                    .build();
            return presigner.presignGetObject(presignRequest).url().toString();
        }
    }

    /**
     * 探测存储能否连通。
     *
     * @param config 配置
     * @return 是否满足
     */
    @Override
    public boolean testConnection(StorageConfig config) {
        try {
            S3ObjectStorage probe = new S3ObjectStorage();
            probe.init(config);
            probe.client.headBucket(HeadBucketRequest.builder().bucket(config.bucketName()).build());
            return true;
        } catch (Exception e) {
            log.warn("[scorpio][file] S3 连接测试失败（endpoint: {} | bucket: {}）: {}",
                    config.endpoint(), config.bucketName(), e.getMessage());
            return false;
        }
    }

    // ==================== 分片（原生 multipart 直通） ====================

    /**
     * 初始化分片上传。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @return 文本
     */
    @Override
    public String initMultipart(String bucket, String objectKey) {
        return client.createMultipartUpload(CreateMultipartUploadRequest.builder()
                .bucket(bucket).key(objectKey).build()).uploadId();
    }

    /**
     * 返回上传分片。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param uploadId 上传标识
     * @param partNumber 分片序号
     * @param part 分片
     * @param partSize 分片大小
     * @return 文本
     */
    @Override
    public String uploadPart(String bucket, String objectKey, String uploadId,
                             int partNumber, InputStream part, long partSize) {
        return client.uploadPart(UploadPartRequest.builder()
                        .bucket(bucket).key(objectKey).uploadId(uploadId)
                        .partNumber(partNumber).build(),
                RequestBody.fromInputStream(part, partSize)).eTag();
    }

    /**
     * 完成分片。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param uploadId 上传标识
     * @param partETags 分片ETags
     */
    @Override
    public void completeMultipart(String bucket, String objectKey, String uploadId, List<String> partETags) {
        List<CompletedPart> parts = new ArrayList<>();
        for (int i = 0; i < partETags.size(); i++) {
            parts.add(CompletedPart.builder().partNumber(i + 1).eTag(partETags.get(i)).build());
        }
        client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(bucket).key(objectKey).uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder().parts(parts).build())
                .build());
    }

    /**
     * abort分片。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param uploadId 上传标识
     */
    @Override
    public void abortMultipart(String bucket, String objectKey, String uploadId) {
        client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                .bucket(bucket).key(objectKey).uploadId(uploadId).build());
    }

    // ==================== 内部 ====================

    private S3Presigner buildPresigner() {
        var builder = S3Presigner.builder().region(region)
                // 实测修复②：presigner 与 client 同源凭证——init 用
                // StaticCredentialsProvider，这里漏配则退回默认链（环境变量/profile/
                // IMDS）——开发机无 AWS 配置时 presign 直接炸
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)));
        if ((StringUtils.hasText(resolvedEndpoint))) {
            // 实测修复①：endpoint 配置惯例是 host:port 裸形（与 init 同源
            // init 拼了 http(s):// 前缀，这里漏拼 → 无 scheme 端点 presign 必炸
            // URISyntaxException Illegal character in scheme name）
            builder = builder.endpointOverride(URI.create(
                    (useHttps ? "https://" : "http://") + resolvedEndpoint));
        }
        return builder.build();
    }
}
