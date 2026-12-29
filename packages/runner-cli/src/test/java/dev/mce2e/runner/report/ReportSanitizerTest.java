package dev.mce2e.runner.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportSanitizerTest {
    @TempDir
    Path tempDir;

    @Test
    void removesRepoRootAndWindowsAbsolutePaths() {
        Path repo = tempDir.resolve("repo");
        String relative = "artifacts" + File.separator + "run" + File.separator + "result.json";
        assertEquals(relative, ReportSanitizer.sanitize(repo.resolve(relative).toString(), repo));
        assertEquals("[absolute-path]", ReportSanitizer.sanitize("C:\\Program Files\\tool\\x.txt", repo));
    }

    @Test
    void keepsUrls() {
        assertEquals("https://example.com/path", ReportSanitizer.sanitize("https://example.com/path", tempDir));
    }
}
