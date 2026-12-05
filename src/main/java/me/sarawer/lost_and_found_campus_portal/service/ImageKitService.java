package me.sarawer.lost_and_found_campus_portal.service;

import io.imagekit.client.ImageKitClient;
import io.imagekit.models.files.FileUploadParams;
import io.imagekit.models.files.FileUploadResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Service
public class ImageKitService {

    private final ImageKitClient imageKitClient;

    public ImageKitService(ImageKitClient imageKitClient) {
        this.imageKitClient = imageKitClient;
    }

    public String uploadImage(MultipartFile file) throws IOException {
        String extension = "";
        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null) {
            int extensionStart = originalFilename.lastIndexOf('.');
            if (extensionStart >= 0 && extensionStart < originalFilename.length() - 1) {
                extension = originalFilename.substring(extensionStart)
                        .replaceAll("[^A-Za-z0-9.]", "");
            }
        }

        FileUploadParams uploadParams = FileUploadParams.builder()
                .fileName(UUID.randomUUID() + extension)
                .file(file.getBytes())
                .folder("/campusfinder")
                .build();

        FileUploadResponse uploadResponse = imageKitClient.files().upload(uploadParams);
        return uploadResponse.url()
                .filter(url -> !url.isBlank())
                .orElseThrow(() -> new IOException("ImageKit did not return an image URL."));
    }
}
