package dev.mce2e.common.client.recording;

import dev.mce2e.protocol.http.BridgeException;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

final class MjpegAvi implements AutoCloseable {
    private static final int HEADER_SIZE = 224;
    private final FileChannel output;
    private final List<Integer> sizes = new ArrayList<>();
    private int width;
    private int height;
    private int largest;

    MjpegAvi(Path path) throws IOException {
        output = FileChannel.open(path, StandardOpenOption.WRITE);
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    void append(byte[] png) throws IOException {
        BufferedImage image = decode(png);
        try {
            if (sizes.isEmpty()) {
                width = image.getWidth();
                height = image.getHeight();
                output.position(HEADER_SIZE);
            } else if (width != image.getWidth() || height != image.getHeight()) {
                throw BridgeException.conflict("RECORD_RESIZED", "Window size changed during recording");
            }
            byte[] jpeg = encode(image);
            int padding = jpeg.length & 1;
            long end = output.position() + 8 + jpeg.length + padding + 8 + 16L * (sizes.size() + 1);
            if (end > Integer.MAX_VALUE) {
                throw BridgeException.unprocessable("RECORD_TOO_LARGE", "AVI exceeds 2 GiB");
            }
            write(buffer(8).put(tag("00dc")).putInt(jpeg.length).flip());
            write(ByteBuffer.wrap(jpeg));
            if (padding != 0) {
                write(ByteBuffer.allocate(1));
            }
            sizes.add(jpeg.length);
            largest = Math.max(largest, jpeg.length);
        } finally {
            image.flush();
        }
    }

    private static BufferedImage decode(byte[] png) throws IOException {
        ImageReader reader = ImageIO.getImageReadersByFormatName("png").next();
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            reader.setInput(input, true, true);
            return reader.read(0);
        } finally {
            reader.dispose();
        }
    }

    private byte[] encode(BufferedImage image) throws IOException {
        BufferedImage rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        try {
            Graphics2D graphics = rgb.createGraphics();
            try {
                graphics.drawImage(image, 0, 0, null);
            } finally {
                graphics.dispose();
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(bytes)) {
                if (!ImageIO.write(rgb, "jpeg", stream)) {
                    throw new IOException("No JPEG writer");
                }
            }
            return bytes.toByteArray();
        } finally {
            rgb.flush();
        }
    }

    void finish(int fps) throws IOException {
        int frames = sizes.size();
        int movieSize = (int) output.position() - HEADER_SIZE + 4;
        ByteBuffer index = buffer(8 + frames * 16);
        index.put(tag("idx1")).putInt(frames * 16);
        int offset = 4;
        for (int size : sizes) {
            index.put(tag("00dc")).putInt(0x10).putInt(offset).putInt(size);
            offset += 8 + size + (size & 1);
        }
        write(index.flip());

        ByteBuffer header = buffer(HEADER_SIZE);
        header.put(tag("RIFF")).putInt((int) output.position() - 8).put(tag("AVI "));
        header.put(tag("LIST")).putInt(192).put(tag("hdrl"));
        header.put(tag("avih")).putInt(56);
        header.putInt(Math.round(1_000_000f / fps)).putInt(largest * fps).putInt(0).putInt(0x10);
        header.putInt(frames).putInt(0).putInt(1).putInt(largest).putInt(width).putInt(height);
        header.putLong(0).putLong(0);

        header.put(tag("LIST")).putInt(116).put(tag("strl"));
        header.put(tag("strh")).putInt(56).put(tag("vids")).put(tag("MJPG"));
        header.putInt(0).putInt(0).putInt(0).putInt(1).putInt(fps).putInt(0).putInt(frames);
        header.putInt(largest).putInt(-1).putInt(0);
        header.putInt(0).putShort((short) width).putShort((short) height);

        header.put(tag("strf")).putInt(40).putInt(40).putInt(width).putInt(height);
        header.putShort((short) 1).putShort((short) 24).put(tag("MJPG")).putInt(width * height * 3);
        header.putLong(0).putLong(0);
        header.put(tag("LIST")).putInt(movieSize).put(tag("movi"));
        output.position(0);
        write(header.flip());
    }

    private static byte[] tag(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static ByteBuffer buffer(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private void write(ByteBuffer bytes) throws IOException {
        while (bytes.hasRemaining()) {
            output.write(bytes);
        }
    }

    @Override
    public void close() throws IOException {
        output.close();
    }
}
