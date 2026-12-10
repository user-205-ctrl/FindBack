package com.findback.service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** 相对路径以数据库所在目录为根，正式库默认写入 data/images。 */
public final class ImageStorageService {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final long MAX_PIXELS = 20_000_000L;
    private static final int MAX_SIDE = 6000;
    private static final int STORED_SIDE = 1100;
    private static final int PREVIEW_SIDE = 640;
    private static final int MAX_THUMBNAILS = 16;
    private static final Pattern STORED_PATH = Pattern.compile("images/[A-Za-z0-9_-]{1,80}\\.(?:jpg|jpeg|png)");
    private final Path dataRoot;
    private final Map<Path, Thumbnail> thumbnails = new LinkedHashMap<>(16, 0.75f, true);

    public ImageStorageService(Path dataRoot) {
        this.dataRoot = dataRoot.toAbsolutePath().normalize();
    }

    public PreparedImage prepare(Path source) throws IOException {
        String filename = source.getFileName().toString().toLowerCase(Locale.ROOT);
        String format;
        if (filename.endsWith(".png")) {
            format = "png";
        } else if (filename.endsWith(".jpg") || filename.endsWith(".jpeg")) {
            format = "jpeg";
        } else {
            throw new IOException("请选择 JPG、JPEG 或 PNG 图片。");
        }
        if (!Files.isRegularFile(source) || source.toAbsolutePath().toString().startsWith("\\\\")) {
            throw new IOException("请选择可读取的本地图片文件。");
        }

        BufferedImage decoded = decode(readBounded(source), format, STORED_SIDE);
        BufferedImage normalized = scale(decoded, STORED_SIDE, format.equals("png"));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            if (!ImageIO.write(normalized, format, output)) {
                throw new IOException("无法编码图片。");
            }
        }
        if (bytes.size() > MAX_BYTES) {
            throw new IOException("处理后的图片超过 5 MB，请选择较小的图片。");
        }
        return new PreparedImage(format, bytes.toByteArray(), scale(normalized, PREVIEW_SIDE, format.equals("png")));
    }

    public String save(PreparedImage image) throws IOException {
        Path directory = imageDirectory(true);
        String name = UUID.randomUUID() + (image.format.equals("png") ? ".png" : ".jpg");
        Path file = directory.resolve(name);
        boolean created = false;
        try (OutputStream output = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            created = true;
            output.write(image.bytes);
        } catch (IOException exception) {
            if (created) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException cleanup) {
                    exception.addSuppressed(cleanup);
                }
            }
            throw exception;
        }
        return "images/" + name;
    }

    public BufferedImage thumbnail(String storedPath) {
        return readStoredImage(storedPath, PREVIEW_SIDE);
    }

    public BufferedImage fullImage(String storedPath) {
        return readStoredImage(storedPath, STORED_SIDE);
    }

    private BufferedImage readStoredImage(String storedPath, int longestSide) {
        if (storedPath == null || !STORED_PATH.matcher(storedPath).matches()) {
            return null;
        }
        try {
            Path file = imageDirectory(false).resolve(storedPath.substring("images/".length()));
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attributes.isRegularFile()) {
                return null;
            }
            boolean preview = longestSide == PREVIEW_SIDE;
            if (preview) {
                synchronized (thumbnails) {
                    Thumbnail cached = thumbnails.get(file);
                    if (cached != null && cached.matches(attributes)) return cached.image();
                    thumbnails.remove(file);
                }
            }
            String format = storedPath.endsWith(".png") ? "png" : "jpeg";
            BufferedImage image = scale(decode(readBounded(file, true), format, longestSide), longestSide, format.equals("png"));
            if (preview) {
                synchronized (thumbnails) {
                    thumbnails.put(file, new Thumbnail(attributes.size(), attributes.lastModifiedTime(), attributes.fileKey(), image));
                    if (thumbnails.size() > MAX_THUMBNAILS) thumbnails.remove(thumbnails.keySet().iterator().next());
                }
            }
            return image;
        } catch (IOException | RuntimeException ignored) {
            // 已有图片损坏或消失不影响物品读取，由界面展示分类占位图。
            return null;
        }
    }

    /** 只用于回收本次写入且未被数据库引用的新文件。 */
    void discard(String storedPath) throws IOException {
        if (storedPath != null && STORED_PATH.matcher(storedPath).matches()) {
            Path file = imageDirectory(false).resolve(storedPath.substring("images/".length()));
            Files.deleteIfExists(file);
        }
    }

    private Path imageDirectory(boolean create) throws IOException {
        Path realRoot = dataRoot.toRealPath();
        if (!dataRoot.equals(realRoot)) {
            throw new IOException("图片存储根目录不能通过链接指向其他位置。");
        }
        Path directory = realRoot.resolve("images");
        if (create) {
            try {
                Files.createDirectory(directory);
            } catch (FileAlreadyExistsException ignored) {
                // 下方仍检查该路径是否为受管目录。
            }
        }
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) || !directory.equals(directory.toRealPath())) {
            throw new IOException("图片存储目录不可用。");
        }
        return directory;
    }

    private static byte[] readBounded(Path file) throws IOException {
        return readBounded(file, false);
    }

    private static byte[] readBounded(Path file, boolean managed) throws IOException {
        try (InputStream input = managed ? Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS) : Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new IOException("图片不能超过 5 MB。");
            }
            return bytes;
        }
    }

    private record Thumbnail(long size, FileTime modified, Object fileKey, BufferedImage image) {
        boolean matches(BasicFileAttributes attributes) {
            return size == attributes.size() && modified.equals(attributes.lastModifiedTime())
                    && java.util.Objects.equals(fileKey, attributes.fileKey());
        }
    }

    private static BufferedImage decode(byte[] bytes, String expected, int target) throws IOException {
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("文件不是可读取的 JPG、JPEG 或 PNG 图片。");
            }
            ImageReader reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase(expected)) {
                    throw new IOException("图片实际格式与扩展名不一致。");
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE
                        || (long) width * height > MAX_PIXELS) {
                    throw new IOException("图片最长边不能超过 6000 像素，总像素不能超过 2000 万。");
                }
                // 先读取尺寸，再抽样解码，避免载入不必要的大位图。
                int subsample = Math.max(1, Math.max(width, height) / target);
                ImageReadParam parameter = reader.getDefaultReadParam();
                parameter.setSourceSubsampling(subsample, subsample, 0, 0);
                return reader.read(0, parameter);
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage scale(BufferedImage image, int limit, boolean alpha) {
        double ratio = Math.min(1d, (double) limit / Math.max(image.getWidth(), image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(image.getHeight() * ratio));
        BufferedImage result = new BufferedImage(width, height, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D canvas = result.createGraphics();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            canvas.drawImage(image, 0, 0, width, height, null);
        } finally {
            canvas.dispose();
        }
        return result;
    }

    public static final class PreparedImage {
        private final String format;
        private final byte[] bytes;
        private final BufferedImage preview;

        private PreparedImage(String format, byte[] bytes, BufferedImage preview) {
            this.format = format;
            this.bytes = bytes;
            this.preview = preview;
        }

        public BufferedImage preview() {
            return preview;
        }
    }
}
