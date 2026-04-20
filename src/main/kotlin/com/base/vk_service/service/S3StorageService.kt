package com.base.vk_service.service

import com.base.vk_service.config.S3Properties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.CreateBucketRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.HeadBucketRequest
import software.amazon.awssdk.services.s3.model.NoSuchBucketException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import java.io.InputStream
import java.net.URI

@Service
class S3StorageService(
    private val s3Client: S3Client,
    private val s3Props: S3Properties,
) {
    private val log = LoggerFactory.getLogger(S3StorageService::class.java)

    fun ensureBucketExists() {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(s3Props.bucket).build())
        } catch (e: NoSuchBucketException) {
            log.info("Creating S3 bucket: {}", s3Props.bucket)
            s3Client.createBucket(CreateBucketRequest.builder().bucket(s3Props.bucket).build())
        }
    }

    fun upload(key: String, bytes: ByteArray, contentType: String): String {
        s3Client.putObject(
            PutObjectRequest.builder()
                .bucket(s3Props.bucket)
                .key(key)
                .contentType(contentType)
                .contentLength(bytes.size.toLong())
                .build(),
            RequestBody.fromBytes(bytes),
        )
        return buildUrl(key)
    }

    fun download(key: String): ByteArray =
        s3Client.getObject(
            GetObjectRequest.builder()
                .bucket(s3Props.bucket)
                .key(key)
                .build(),
        ).readBytes()

    fun downloadFromUrl(url: String): ByteArray =
        URI.create(url).toURL().openStream().use(InputStream::readBytes)

    fun buildUrl(key: String): String {
        val base = s3Props.publicUrl.ifBlank { s3Props.endpoint }
        return "$base/${s3Props.bucket}/$key"
    }
}
