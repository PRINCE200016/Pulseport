package com.pulseport.branding;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Checks for uploaded images (logo M6.3, welcome-page photos W1): PNG, JPEG or WebP taken from the
 * file's first bytes, never from its name or declared type (SVG is refused: it can carry scripts),
 * and at most {@link #MAX_BYTES}. Errors are VALIDATION_ERROR on the field {@code file}.
 */
public final class ImageUploads {

    public static final int MAX_BYTES = 1024 * 1024;

    public enum ImageType {
        PNG("image/png"), JPEG("image/jpeg"), WEBP("image/webp");

        public final String mediaType;

        ImageType(String mediaType) {
            this.mediaType = mediaType;
        }
    }

    /** A checked upload: its bytes and detected type. */
    public record Image(byte[] bytes, ImageType type) {}

    private ImageUploads() {}

    public static Image check(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw invalid("Choose an image file");
        }
        if (file.getSize() > MAX_BYTES) {
            throw invalid("The image must be at most 1 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw invalid("The file could not be read");
        }
        return new Image(bytes, detect(bytes).orElseThrow(() -> invalid("Upload a PNG, JPEG or WebP image")));
    }

    /** The image type from its signature bytes. */
    public static Optional<ImageType> detect(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return Optional.of(ImageType.PNG);
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of(ImageType.JPEG);
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return Optional.of(ImageType.WEBP);
        }
        return Optional.empty();
    }

    public static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem("file", message)));
    }
}
