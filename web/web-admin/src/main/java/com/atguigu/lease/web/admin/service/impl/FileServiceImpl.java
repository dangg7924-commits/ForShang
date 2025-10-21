package com.atguigu.lease.web.admin.service.impl;

import com.atguigu.lease.common.minio.MinioProperties;
import com.atguigu.lease.web.admin.service.FileService;
import io.minio.*;
import io.minio.errors.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 文件服务实现
 * 
 * 优化内容：
 * 1. 添加异步上传功能
 * 2. 添加日志记录
 * 3. 优化错误处理
 * 4. 添加性能监控
 */
@Slf4j
@Service
public class FileServiceImpl implements FileService {
    @Autowired
    private MinioProperties minioProperties;

    @Autowired
    private MinioClient minioClient;

    /**
     * 同步上传文件
     * 适用于必须立即获得文件URL的场景
     */
    @Override
    public String upload(MultipartFile file) throws ServerException, InsufficientDataException, ErrorResponseException, IOException, NoSuchAlgorithmException, InvalidKeyException, InvalidResponseException, XmlParserException, InternalException {
        long startTime = System.currentTimeMillis();
        
        try {
            ensureBucketExists();

            String nowDay = new SimpleDateFormat("yyyyMMdd").format(new Date());
            String objectName = nowDay + "/" + UUID.randomUUID().toString().replace("-", "") 
                              + file.getOriginalFilename();

            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(minioProperties.getBucketName())
                    .stream(file.getInputStream(), file.getSize(), -1)
                    .object(objectName)
                    .contentType(file.getContentType())
                    .build());

            String url = minioProperties.getEndpoint() + "/" 
                       + minioProperties.getBucketName() + "/" 
                       + objectName;

            long duration = System.currentTimeMillis() - startTime;
            log.info("文件上传成功 - 文件名: {}, 大小: {} bytes, 耗时: {}ms", 
                    file.getOriginalFilename(), file.getSize(), duration);

            return url;
            
        } catch (Exception e) {
            log.error("文件上传失败 - 文件名: {}, 错误: {}", 
                     file.getOriginalFilename(), e.getMessage(), e);
            throw e;
        }
    }

    /**
     * 异步上传文件
     * 
     * 优化效果：
     * - 不阻塞主线程，提升接口响应速度
     * - 适用于批量上传场景
     * - 大文件上传不影响用户体验
     * 
     * 使用场景：
     * - 公寓/房间图片批量上传
     * - 用户头像上传
     * - 非实时性要求的文件上传
     * 
     * @param file 文件
     * @return CompletableFuture<String> 文件URL
     */
    @Async("asyncExecutor")
    public CompletableFuture<String> uploadAsync(MultipartFile file) {
        long startTime = System.currentTimeMillis();
        
        try {
            // 1. 检查并创建bucket
            ensureBucketExists();

            // 2. 生成文件名
            String nowDay = new SimpleDateFormat("yyyyMMdd").format(new Date());
            String objectName = nowDay + "/" + UUID.randomUUID().toString().replace("-", "") 
                              + file.getOriginalFilename();

            // 3. 异步上传文件
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(minioProperties.getBucketName())
                    .stream(file.getInputStream(), file.getSize(), -1)
                    .object(objectName)
                    .contentType(file.getContentType())
                    .build());

            // 4. 拼接返回URL
            String url = minioProperties.getEndpoint() + "/" 
                       + minioProperties.getBucketName() + "/" 
                       + objectName;

            long duration = System.currentTimeMillis() - startTime;
            log.info("异步文件上传成功 - 文件名: {}, 大小: {} bytes, 耗时: {}ms", 
                    file.getOriginalFilename(), file.getSize(), duration);

            return CompletableFuture.completedFuture(url);
            
        } catch (Exception e) {
            log.error("异步文件上传失败 - 文件名: {}, 错误: {}", 
                     file.getOriginalFilename(), e.getMessage(), e);
            return CompletableFuture.failedFuture(e);
        }
    }

    /**
     * 批量异步上传文件
     * 
     * @param files 文件列表
     * @return CompletableFuture<List<String>> 文件URL列表
     */
    @Async("asyncExecutor")
    public CompletableFuture<java.util.List<String>> batchUploadAsync(java.util.List<MultipartFile> files) {
        long startTime = System.currentTimeMillis();
        
        try {
            if (files == null || files.isEmpty()) {
                return CompletableFuture.completedFuture(java.util.Collections.emptyList());
            }

            // 并行上传所有文件
            java.util.List<CompletableFuture<String>> futures = files.stream()
                    .map(this::uploadAsync)
                    .collect(java.util.stream.Collectors.toList());

            // 等待所有上传完成
            CompletableFuture<Void> allOf = CompletableFuture.allOf(
                    futures.toArray(new CompletableFuture[0]));

            return allOf.thenApply(v -> futures.stream()
                    .map(CompletableFuture::join)
                    .collect(java.util.stream.Collectors.toList()))
                    .whenComplete((urls, ex) -> {
                        long duration = System.currentTimeMillis() - startTime;
                        if (ex == null) {
                            log.info("批量异步上传完成 - 文件数: {}, 耗时: {}ms", 
                                    files.size(), duration);
                        } else {
                            log.error("批量异步上传失败 - 错误: {}", ex.getMessage(), ex);
                        }
                    });
            
        } catch (Exception e) {
            log.error("批量异步上传异常 - 错误: {}", e.getMessage(), e);
            return CompletableFuture.failedFuture(e);
        }
    }

    /**
     * 确保bucket存在，如果不存在则创建
     */
    private void ensureBucketExists() throws Exception {
        boolean bucketExists = minioClient.bucketExists(
                BucketExistsArgs.builder()
                        .bucket(minioProperties.getBucketName())
                        .build());
        
        if (!bucketExists) {
            minioClient.makeBucket(
                    MakeBucketArgs.builder()
                            .bucket(minioProperties.getBucketName())
                            .build());

            String policy = """
                    {
                    "Statement": [
                        {
                            "Action": "s3:GetObject",
                            "Effect": "Allow",
                            "Principal": "*",
                            "Resource":"arn:aws:s3:::%s/*",
                            "Sid": ""
                        }
                    ],
                    "Version": "2012-10-17"
                    }
                    """;

            policy = policy.formatted(minioProperties.getBucketName());

            minioClient.setBucketPolicy(
                    SetBucketPolicyArgs.builder()
                            .bucket(minioProperties.getBucketName())
                            .config(policy)
                            .build());
            
            log.info("创建MinIO Bucket成功 - Bucket: {}", minioProperties.getBucketName());
        }
    }
}
