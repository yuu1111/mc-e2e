package dev.mce2e.runner.drive;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class DriveSkill {
    private DriveSkill() {}

    static String text() throws IOException {
        try (InputStream stream = DriveSkill.class.getResourceAsStream("/dev/mce2e/runner/spec.md")) {
            if (stream == null) {
                throw new IOException("Missing packaged specification");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }
}
