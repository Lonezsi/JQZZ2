package com.lonezsi.jqzz.service;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import com.lonezsi.jqzz.model.Image;
import com.lonezsi.jqzz.model.ImageVisibility;
import com.lonezsi.jqzz.repository.ImageRepository;

@Service
public class ImageService {

    private final ImageRepository imageRepository;

    public ImageService(ImageRepository imageRepository) {
        this.imageRepository = imageRepository;
    }

    @Value("${jqzz.pictures.per-hour:30}") int perHour = 30;
    @Value("${jqzz.pictures.per-account-mb:200}") long perAccountMb = 200;
    @Value("${jqzz.pictures.total-mb:5120}") long totalMb = 5120;

    /**
     * Whether a picture of {@code adding} bytes may be kept (Condom report, finding 2): an
     * uploader is needed, an account may add only so many new pictures an hour and keep only so
     * many MB, and the whole store has a ceiling so nobody can fill the disk. {@code freeing} is
     * what a replaced picture gives back.
     */
    private void roomFor(String uploader, long adding, long freeing, boolean isNew) {
        if (uploader == null || uploader.isBlank()) throw new IllegalArgumentException("Sign in first");
        if (isNew && imageRepository.countByUploadedByAndCreatedAtAfter(uploader, LocalDateTime.now().minusHours(1)) >= perHour) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "That's a lot of pictures in an hour: try again in a while");
        }
        long mine = bytes(imageRepository.bytesOf(uploader));
        if (mine - freeing + adding > perAccountMb * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "Your pictures are over " + perAccountMb + " MB together: delete some first");
        }
        long all = bytes(imageRepository.bytesStored());
        if (all - freeing + adding > totalMb * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.INSUFFICIENT_STORAGE, "The picture store is full for now");
        }
    }

    private static long bytes(Number n) { return n == null ? 0 : n.longValue(); }

    /**
     * Upload an image. Validates uniqueness of handle based on visibility.
     */
    public Image uploadImage(String handle, String ownerId, ImageVisibility visibility, MultipartFile file) throws IOException {
        String uploader = ownerId;
        // Validate handle format (alphanumeric, no colons)
        if (!handle.matches("^[a-zA-Z0-9_]{1,40}$")) {
            throw new IllegalArgumentException("Handle must contain only letters, numbers, and underscores, up to 40");
        }

        // Public images belong to everyone: they are looked up by handle with no owner
        if (visibility == ImageVisibility.PUBLIC) {
            ownerId = null;
        } else if (ownerId == null || ownerId.isBlank()) {
            throw new IllegalArgumentException("Owner ID required for non-public images");
        }

        // Check uniqueness
        if (visibility == ImageVisibility.PUBLIC) {
            if (imageRepository.existsByHandleAndOwnerIdIsNull(handle)) {
                throw new IllegalArgumentException("Public image handle already exists");
            }
        } else {
            // private or semi-private
            if (imageRepository.existsByOwnerIdAndHandle(ownerId, handle)) {
                throw new IllegalArgumentException("You already have an image with that handle");
            }
        }

        byte[] data = file.getBytes();
        // what it is, from its bytes: the type the browser sent is the sender's word (PictureType)
        String mimeType = PictureType.require(data);
        roomFor(uploader, data.length, 0, true);

        Image image = new Image(handle, ownerId, visibility, data, mimeType);
        image.setUploadedBy(uploader);
        return imageRepository.save(image);
    }

    /**
     * A private picture of someone's that didn't come from an upload form (a
     * drawing, a picture from a web address), under a handle made free from
     * {@code base}: "drawing", then "drawing_2" and so on.
     */
    public Image keep(String ownerId, String base, byte[] data, String mimeType) {
        return keep(ownerId, base, data, mimeType, ImageVisibility.PRIVATE, null);
    }

    /** As above, with who can see it and, for a picture fetched from the web, the address it came from. */
    public Image keep(String ownerId, String base, byte[] data, String mimeType, ImageVisibility visibility, String sourceUrl) {
        if (ownerId == null || ownerId.isBlank()) throw new IllegalArgumentException("Sign in first");
        mimeType = PictureType.require(data);
        roomFor(ownerId, data.length, 0, true);
        String stem = base == null ? "" : base.toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (stem.isEmpty()) stem = "picture";
        if (stem.length() > 40) stem = stem.substring(0, 40).replaceAll("_+$", "");
        String handle = stem;
        for (int n = 2; imageRepository.existsByOwnerIdAndHandle(ownerId, handle); n++) handle = stem + "_" + n;
        Image image = new Image(handle, ownerId, visibility, data, mimeType);
        image.setUploadedBy(ownerId);
        image.setSourceUrl(sourceUrl);
        return imageRepository.save(image);
    }

    /** A new picture for one of your own, keeping its handle and whoever can see it: a drawing saved again. */
    public Image replace(Long id, String userId, byte[] data, String mimeType) {
        mimeType = PictureType.require(data);
        Image img = imageRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Image not found"));
        if (userId == null || !isUploadedBy(id, userId)) throw new SecurityException("You can only change your own images");
        roomFor(userId, data.length, img.getData() == null ? 0 : img.getData().length, false);
        img.setData(data);
        img.setMimeType(mimeType);
        return imageRepository.save(img);
    }

    /**
     * Resolve a reference string to an image ID (or URL). The reference can be:
     * - "handle" (public)
     * - ":handle" (current user's private/semi-private)
     * - "ownerhandle:handle" (other user's private/semi-private; older
     *   references have the owner's id there, which still works)
     * Returns the image ID or null if not found/accessible.
     */
    public Optional<Long> resolveReference(String ref, String currentUserId) {
        if (ref == null || ref.isBlank()) return Optional.empty();

        String[] parts = ref.split(":", 2);
        if (parts.length == 2) {
            // username:handle
            String username = Handles.owner(parts[0]);
            String handle = parts[1];
            if (username.isEmpty()) {
                // ":handle" case – current user
                return imageRepository.findByOwnerIdAndHandle(currentUserId, handle)
                        .map(Image::getId);
            } else {
                // other user
                // For other users, we should allow access only if the image is semi-private? Actually private images shouldn't be accessible to others.
                // Let's assume: other users can only see semi-private images.
                Optional<Image> opt = imageRepository.findByOwnerIdAndHandle(username, handle);
                if (opt.isPresent()) {
                    Image img = opt.get();
                    if (img.getVisibility() == ImageVisibility.PRIVATE && !img.getOwnerId().equals(currentUserId)) {
                        return Optional.empty(); // not accessible
                    }
                    return opt.map(Image::getId);
                }
                return Optional.empty();
            }
        } else {
            // public handle
            return imageRepository.findByHandleAndOwnerIdIsNull(ref).map(Image::getId);
        }
    }

    /**
     * Get image data by ID, checking access rights.
     */
    public Optional<byte[]> getImageData(Long id, String currentUserId) {
        Optional<Image> opt = imageRepository.findById(id);
        if (opt.isEmpty()) return Optional.empty();

        Image img = opt.get();
        if (img.getOwnerId() != null && !img.getOwnerId().equals(currentUserId)
                && img.getVisibility() == ImageVisibility.PRIVATE) {
            return Optional.empty(); // not accessible
        }
        return Optional.of(img.getData());
    }

    public String getMimeType(Long id) {
        return imageRepository.findById(id).map(Image::getMimeType).orElse(null);
    }

    public List<Image> listAccessibleImages(String currentUserId) {
        return imageRepository.findAllAccessibleByUser(currentUserId);
    }

    /** Whether they uploaded it themselves (older images only know their owner). */
    public boolean isUploadedBy(Long id, String userId) {
        return imageRepository.existsByIdAndUploadedBy(id, userId) || imageRepository.existsByIdAndOwnerId(id, userId);
    }

    /** The images someone uploaded, public ones included. */
    public List<Image> listMine(String userId) {
        return imageRepository.findMine(userId);
    }

    /**
     * Public, semi-private or private, with the same handle rules as uploading:
     * a public handle must be free among public images, a private one among the
     * owner's own. Its reference changes with it ("handle" or "owner:handle").
     */
    public Image changeVisibility(Long id, String currentUserId, ImageVisibility visibility) {
        Image img = imageRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Image not found"));
        String owner = img.getUploadedBy() != null ? img.getUploadedBy() : img.getOwnerId();
        if (currentUserId == null || !currentUserId.equals(owner)) {
            throw new SecurityException("You can only change your own images");
        }
        if (visibility == ImageVisibility.PUBLIC) {
            if (img.getOwnerId() != null && imageRepository.existsByHandleAndOwnerIdIsNull(img.getHandle())) {
                throw new IllegalArgumentException("Public image handle already exists");
            }
            img.setOwnerId(null);
        } else {
            if (img.getOwnerId() == null && imageRepository.existsByOwnerIdAndHandle(owner, img.getHandle())) {
                throw new IllegalArgumentException("You already have an image with that handle");
            }
            img.setOwnerId(owner);
        }
        img.setVisibility(visibility);
        return imageRepository.save(img);
    }

    public void deleteImage(Long id, String currentUserId) {
        Image img = imageRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Image not found"));
        if (currentUserId == null || !(currentUserId.equals(img.getUploadedBy()) || currentUserId.equals(img.getOwnerId()))) {
            throw new SecurityException("You can only delete your own images");
        }
        imageRepository.deleteById(id);
    }
}