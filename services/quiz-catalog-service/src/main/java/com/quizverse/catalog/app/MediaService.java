package com.quizverse.catalog.app;

import com.quizverse.chassis.web.ApiException;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.SetBucketPolicyArgs;
import io.minio.StatObjectArgs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.Map;
import java.util.UUID;

/** Stores quiz media in MinIO (S3 compatible). Only admins can upload; files get random names. */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    private static final Map<String, String> ALLOWED = Map.of(
            "image/png", "png", "image/jpeg", "jpg", "image/webp", "webp", "image/gif", "gif",
            "audio/mpeg", "mp3", "audio/ogg", "ogg", "audio/wav", "wav", "audio/x-wav", "wav",
            "video/mp4", "mp4", "video/webm", "webm");

    private final MinioClient minio;
    private final String bucket;
    private final String publicUrl;

    public MediaService(@Value("${minio.endpoint}") String endpoint, @Value("${minio.access-key}") String access,
                        @Value("${minio.secret-key}") String secret, @Value("${minio.bucket}") String bucket,
                        @Value("${minio.public-url}") String publicUrl) {
        this.minio = MinioClient.builder().endpoint(endpoint).credentials(access, secret).build();
        this.bucket = bucket;
        this.publicUrl = publicUrl;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureBucket() {
        try {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            // anonymous read-only access for media objects (quiz images are not secret)
            String policy = """
                    {"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"AWS":["*"]},
                    "Action":["s3:GetObject"],"Resource":["arn:aws:s3:::%s/*"]}]}""".formatted(bucket);
            minio.setBucketPolicy(SetBucketPolicyArgs.builder().bucket(bucket).config(policy).build());
        } catch (Exception e) {
            log.error("MinIO bucket initialization failed", e);
        }
    }

    public String publicUrl() {
        return publicUrl;
    }

    /** Used by the seed loader: stores a bundled media file under a fixed name unless it already exists. */
    public void putIfAbsent(String name, byte[] bytes, String contentType) throws Exception {
        try {
            minio.statObject(StatObjectArgs.builder().bucket(bucket).object(name).build());
            return; // already there
        } catch (io.minio.errors.ErrorResponseException notFound) {
            // continue and upload
        }
        minio.putObject(PutObjectArgs.builder().bucket(bucket).object(name)
                .stream(new java.io.ByteArrayInputStream(bytes), bytes.length, -1).contentType(contentType).build());
    }

    public String upload(MultipartFile file) {
        String ext = ALLOWED.get(file.getContentType());
        if (ext == null) {
            throw ApiException.badRequest("UNSUPPORTED_MEDIA", "Desteklenmeyen dosya türü");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw ApiException.badRequest("FILE_TOO_LARGE", "Dosya en fazla 5 MB olabilir");
        }
        String name = UUID.randomUUID() + "." + ext;
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(12);
            if (!MagicBytes.matches(file.getContentType(), head)) {
                throw ApiException.badRequest("CONTENT_MISMATCH", "Dosya içeriği türüyle uyuşmuyor");
            }
            try (InputStream body = file.getInputStream()) {
                minio.putObject(PutObjectArgs.builder().bucket(bucket).object(name)
                        .stream(body, file.getSize(), -1).contentType(file.getContentType()).build());
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Upload failed", e);
        }
        return publicUrl + "/" + name;
    }

    /** Very small magic-number check so a renamed executable cannot be uploaded as an image. */
    static final class MagicBytes {
        static boolean matches(String type, byte[] h) {
            if (h.length < 4) return false;
            return switch (type) {
                case "image/png" -> (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
                case "image/jpeg" -> (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8;
                case "image/gif" -> h[0] == 'G' && h[1] == 'I' && h[2] == 'F';
                case "image/webp" -> h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[8] == 'W' && h[9] == 'E';
                case "audio/wav", "audio/x-wav" -> h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[8] == 'W' && h[9] == 'A';
                default -> true; // audio/video containers vary; size + type limits still apply
            };
        }
    }
}
