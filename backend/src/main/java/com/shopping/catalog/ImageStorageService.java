package com.shopping.catalog;

import com.shopping.common.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

@Service
public class ImageStorageService {

    private static final Logger log = LoggerFactory.getLogger(ImageStorageService.class);
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final String PUBLIC_PREFIX = "/uploads/";

    private final Path uploadRoot;
    private final Path productImageDirectory;

    public ImageStorageService(UploadProperties properties) {
        this.uploadRoot = Paths.get(properties.dir()).toAbsolutePath().normalize();
        this.productImageDirectory = uploadRoot.resolve("products");
        try {
            Files.createDirectories(productImageDirectory);
        } catch (IOException exception) {
            throw new IllegalStateException("无法创建图片上传目录: " + productImageDirectory, exception);
        }
    }

    public String storeProductImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("请选择图片文件");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "UPLOAD_TOO_LARGE", "单张图片不能超过 5 MB");
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw ApiException.badRequest("图片文件名不能为空");
        }
        String lowerName = originalName.toLowerCase(Locale.ROOT);
        String extension = lowerName.contains(".")
                ? lowerName.substring(lowerName.lastIndexOf('.') + 1)
                : "";
        if (!extension.equals("jpg") && !extension.equals("jpeg")
                && !extension.equals("png") && !extension.equals("webp")) {
            throw ApiException.badRequest("仅支持 JPG、JPEG、PNG、WebP 图片");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw ApiException.internal("读取上传文件失败");
        }
        String detected = detectFormat(bytes);
        if (detected == null) {
            throw ApiException.badRequest("图片内容格式不受支持");
        }
        String canonicalExtension = switch (detected) {
            case "jpeg" -> "jpg";
            case "png" -> "png";
            case "webp" -> "webp";
            default -> "";
        };
        boolean extensionMatches = switch (detected) {
            case "jpeg" -> extension.equals("jpg") || extension.equals("jpeg");
            case "png" -> extension.equals("png");
            case "webp" -> extension.equals("webp");
            default -> false;
        };
        if (!extensionMatches) {
            throw ApiException.badRequest("图片扩展名与文件内容不一致");
        }

        String filename = UUID.randomUUID().toString().replace("-", "") + "." + canonicalExtension;
        Path target = productImageDirectory.resolve(filename).normalize();
        if (!target.startsWith(productImageDirectory)) {
            throw ApiException.badRequest("非法图片路径");
        }
        try {
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw ApiException.internal("保存图片失败");
        }
        return "/uploads/products/" + filename;
    }

    public void deleteByUrl(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(PUBLIC_PREFIX)) {
            return;
        }
        String relative = imageUrl.substring(PUBLIC_PREFIX.length());
        Path target = uploadRoot.resolve(relative).normalize();
        if (!target.startsWith(uploadRoot) || !target.startsWith(productImageDirectory)) {
            return;
        }
        // Seed images are part of the disposable demo baseline and must survive a
        // database reset; only application-uploaded files are physically removed.
        if (relative.startsWith("products/seed/")) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            log.warn("Could not delete image file {}", target, exception);
        }
    }

    private static String detectFormat(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A
                && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return "png";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        return null;
    }
}
