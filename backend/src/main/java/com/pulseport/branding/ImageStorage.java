package com.pulseport.branding;

/**
 * External image storage for gym logos (M6.3, D19: never in the database). The production
 * implementation is {@link CloudinaryImageStorage}; tests replace it.
 */
public interface ImageStorage {

    /** False when the provider has no credentials; uploads then fail with STORAGE_UNAVAILABLE. */
    boolean configured();

    /**
     * Stores the image under {@code publicId}, replacing any earlier image with that id.
     *
     * @return the HTTPS delivery URL
     * @throws ImageStorageException when the provider is not configured, unreachable or refuses the image
     */
    String upload(String publicId, byte[] image, String contentType);

    /** Like {@link #upload(String, byte[], String)}, shrinking the stored image to fit maxPixels x maxPixels. */
    String upload(String publicId, byte[] image, String contentType, int maxPixels);

    /** Removes the image; a missing image is not an error. */
    void delete(String publicId);

    class ImageStorageException extends RuntimeException {
        public ImageStorageException(String message) {
            super(message);
        }

        public ImageStorageException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
