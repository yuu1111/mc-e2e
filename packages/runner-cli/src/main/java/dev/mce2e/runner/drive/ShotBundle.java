package dev.mce2e.runner.drive;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.snapshot.ShotOptions;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map.Entry;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class ShotBundle {
    private ShotBundle() {}

    static void save(Path output, byte[] bytes, JsonObject result) throws IOException {
        LinkedHashMap<Path, byte[]> files = new LinkedHashMap<Path, byte[]>();
        JsonObject paths = new JsonObject();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (String stage : ShotOptions.LAYERS) {
                ZipEntry entry = zip.getNextEntry();
                if (entry == null || !entry.getName().equals(stage + ".png")) {
                    throw new IOException("Missing " + stage);
                }
                String name = output.getFileName().toString();
                Path dest = stage.equals("final") ? output : output.resolveSibling(name.substring(0, name.length() - 4) + "-" + stage + ".png");
                if (Files.exists(dest)) {
                    throw new java.nio.file.FileAlreadyExistsException(dest.toString());
                }
                int limit = Protocol.MAX_SCREENSHOT_BYTES;
                byte[] png = zip.readNBytes(limit + 1);
                if (png.length > limit || png.length < 8 || java.nio.ByteBuffer.wrap(png).getLong() != 0x89504e470d0a1a0aL) {
                    throw new IOException("Invalid PNG for " + stage);
                }
                files.put(dest, png);
                paths.addProperty(stage, dest.toString());
            }
            if (zip.getNextEntry() != null) {
                throw new IOException("Unexpected capture");
            }
        }
        for (Entry<Path, byte[]> file : files.entrySet()) {
            Files.write(file.getKey(), file.getValue(), StandardOpenOption.CREATE_NEW);
        }
        result.add("paths", paths);
        result.addProperty("bytes", files.get(output).length);
    }
}
