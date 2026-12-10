package com.findback.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImageStorageServiceTest {
    @TempDir Path root;

    @Test
    void storesIndependentImageAndKeepsAspectRatio() throws Exception {
        Path source = picture("selected.PNG", "png", 1500, 500);
        var storage = new ImageStorageService(root);
        var prepared = storage.prepare(source);
        assertTrue(Math.abs(prepared.preview().getWidth() - 3d * prepared.preview().getHeight()) < 3d);
        String saved = storage.save(prepared);
        String second = storage.save(prepared);
        assertNotEquals(saved, second);
        assertTrue(saved.matches("images/[0-9a-f-]+\\.png"));
        Files.delete(source);
        BufferedImage preview = new ImageStorageService(root).thumbnail(saved);
        assertNotNull(preview);
        assertTrue(Math.abs(preview.getWidth() - 3d * preview.getHeight()) < 3d);
    }

    @Test
    void acceptsJpegWithBothSupportedExtensions() throws Exception {
        var storage = new ImageStorageService(root);
        for (String name : new String[]{"first.jpg", "second.jpeg"}) {
            String saved = storage.save(storage.prepare(picture(name, "jpeg", 80, 45)));
            assertTrue(saved.endsWith(".jpg"));
            assertNotNull(storage.thumbnail(saved));
        }
    }

    @Test
    void rejectsFalseExtensionsAndCorruptImages() throws Exception {
        var storage = new ImageStorageService(root);
        assertThrows(IOException.class, () -> storage.prepare(picture("fake.jpg", "png", 15, 10)));
        assertThrows(IOException.class, () -> storage.prepare(picture("unaccepted.gif", "gif", 15, 10)));
        Path corrupt = Files.writeString(root.resolve("corrupt.png"), "not an image");
        assertThrows(IOException.class, () -> storage.prepare(corrupt));
    }

    @Test
    void rejectsOversizedFilesAndDimensions() throws Exception {
        var storage = new ImageStorageService(root);
        Path oversized = root.resolve("too-big.png");
        try (RandomAccessFile file = new RandomAccessFile(oversized.toFile(), "rw")) {
            file.setLength(ImageStorageService.MAX_BYTES + 1L);
        }
        assertThrows(IOException.class, () -> storage.prepare(oversized));
        Path tooWide = picture("too-wide.png", "png", 6001, 3);
        assertThrows(IOException.class, () -> storage.prepare(tooWide));
    }

    @Test
    void rejectsUnmanagedPathsAndHandlesMissingOrDamagedImages() throws Exception {
        var storage = new ImageStorageService(root);
        Path original = picture("other.png", "png", 20, 20);
        assertNull(storage.thumbnail("images/../other.png"));
        assertNull(storage.thumbnail(original.toString()));
        assertNull(storage.thumbnail("images/not-there.png"));
        String saved = storage.save(storage.prepare(original));
        Files.writeString(root.resolve(saved), "damaged");
        assertNull(storage.thumbnail(saved));
    }

    @Test
    void reusesThumbnailOnlyWhileManagedFileIsUnchanged() throws Exception {
        var storage = new ImageStorageService(root);
        String path = storage.save(storage.prepare(picture("portrait.png", "png", 40, 90)));
        var first = storage.thumbnail(path);
        assertNotNull(first);
        assertSame(first, storage.thumbnail(path));
        Files.writeString(root.resolve(path), "damaged after first render");
        assertNull(storage.thumbnail(path));
    }

    private Path picture(String name, String type, int width, int height) throws IOException {
        Path path = root.resolve(name);
        assertTrue(ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), type, path.toFile()));
        return path;
    }
}
