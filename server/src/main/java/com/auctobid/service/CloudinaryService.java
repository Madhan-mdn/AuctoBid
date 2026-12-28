package com.auctobid.service;

import com.auctobid.config.CloudinaryConfig;
import com.auctobid.exception.AppException;
import com.cloudinary.Cloudinary;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CloudinaryService {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryService.class);
    private static final List<String> ALLOWED_MIME_TYPES = List.of("image/jpeg", "image/png", "image/webp");
    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    private static final String DEFAULT_FOLDER = "auctobid/auctions";

    private final Cloudinary cloudinary;
    private final CloudinaryConfig cloudinaryConfig;

    public CloudinaryService(Cloudinary cloudinary, CloudinaryConfig cloudinaryConfig) {
        this.cloudinary = cloudinary;
        this.cloudinaryConfig = cloudinaryConfig;
    }

    public record UploadedImage(String imageUrl, String publicId) {}

    public UploadedImage uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException("Empty image file cannot be uploaded.", HttpStatus.BAD_REQUEST);
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
            throw new AppException("Only JPG, PNG, and WebP images are allowed.", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new AppException("Each image must be 5 MB or smaller.", HttpStatus.BAD_REQUEST);
        }
        if (!cloudinaryConfig.isConfigured()) {
            log.error("Cloudinary upload attempted without credentials configured.");
            throw new AppException("Image upload service is temporarily unavailable.", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(
                    file.getBytes(),
                    Map.of("folder", DEFAULT_FOLDER, "resource_type", "image")
            );
            String secureUrl = String.valueOf(result.get("secure_url"));
            String publicId = String.valueOf(result.get("public_id"));
            return new UploadedImage(secureUrl, publicId);
        } catch (IOException ex) {
            throw new AppException("Image upload failed: " + ex.getMessage(), HttpStatus.BAD_GATEWAY);
        }
    }

    public void deleteImage(String publicId) {
        if (publicId == null || publicId.isBlank() || !cloudinaryConfig.isConfigured()) {
            return;
        }
        try {
            cloudinary.uploader().destroy(publicId, Map.of());
        } catch (Exception ex) {
            log.warn("Failed to delete Cloudinary image {}: {}", publicId, ex.getMessage());
        }
    }
}
