package com.sakai.backend.catalog;

import com.github.f4b6a3.uuid.UuidCreator;
import com.sakai.backend.common.exception.UnprocessableEntityException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores admin-uploaded product images on the local filesystem after proving the
 * bytes are a real image. The request's declared content type is advisory only —
 * the file's magic bytes are the source of truth, so an executable renamed to
 * {@code .jpg} is rejected.
 */
@Service
public class ImageStorageService {

    /** Image formats we accept, identified purely by their leading bytes. */
    private enum ImageType {
        JPEG("jpg"),
        PNG("png"),
        GIF("gif"),
        WEBP("webp");

        private final String extension;

        ImageType(String extension) {
            this.extension = extension;
        }
    }

    private final Path uploadDir;
    private final long maxBytes;
    private final String publicBaseUrl;

    public ImageStorageService(
            @Value("${app.uploads.dir}") String uploadDir,
            @Value("${app.uploads.max-bytes}") long maxBytes,
            @Value("${app.backend.base-url}") String backendBaseUrl) {
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
        this.publicBaseUrl = backendBaseUrl;
    }

    /**
     * Validates and stores an uploaded image.
     *
     * @param file the multipart image
     * @return the public URL under which the stored image is served
     * @throws UnprocessableEntityException if the file is empty, too large, or not a recognised image
     */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new UnprocessableEntityException("Image file is required");
        }
        if (file.getSize() > maxBytes) {
            throw new UnprocessableEntityException(
                    "Image exceeds the maximum size of " + (maxBytes / 1024) + " KB");
        }

        byte[] bytes = readBytes(file);
        ImageType type = detectType(bytes).orElseThrow(() -> new UnprocessableEntityException(
                "Unsupported image. Only JPEG, PNG, GIF, or WebP files are allowed"));

        String filename = UuidCreator.getTimeOrderedEpoch() + "." + type.extension;
        writeFile(bytes, filename);
        return publicBaseUrl + "/uploads/" + filename;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UnprocessableEntityException("Could not read the uploaded file");
        }
    }

    private void writeFile(byte[] bytes, String filename) {
        try {
            Files.createDirectories(uploadDir);
            Files.write(uploadDir.resolve(filename), bytes);
        } catch (IOException e) {
            // A storage failure is a server fault, not the client's — surface as 500.
            throw new IllegalStateException("Failed to store uploaded image", e);
        }
    }

    private Optional<ImageType> detectType(byte[] b) {
        if (startsWith(b, 0xFF, 0xD8, 0xFF)) {
            return Optional.of(ImageType.JPEG);
        }
        if (startsWith(b, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return Optional.of(ImageType.PNG);
        }
        if (startsWith(b, 0x47, 0x49, 0x46, 0x38)) {
            return Optional.of(ImageType.GIF);
        }
        if (isWebp(b)) {
            return Optional.of(ImageType.WEBP);
        }
        return Optional.empty();
    }

    /** WebP is a RIFF container whose form-type (bytes 8-11) is "WEBP". */
    private boolean isWebp(byte[] b) {
        return b.length >= 12
                && startsWith(b, 0x52, 0x49, 0x46, 0x46)
                && (b[8] & 0xFF) == 0x57 && (b[9] & 0xFF) == 0x45
                && (b[10] & 0xFF) == 0x42 && (b[11] & 0xFF) == 0x50;
    }

    private boolean startsWith(byte[] b, int... prefix) {
        if (b.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((b[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
