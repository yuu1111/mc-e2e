package dev.mce2e.runner.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DiagnosticProcess {
    private DiagnosticProcess() {}

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.in.read();
            return;
        }
        System.out.println("[main/INFO] java.net.BindException: token=private-value --secret");
        Files.createFile(Path.of("hs_err_pid42.log"));
        Path logs = Files.createDirectories(Path.of("logs"));
        Files.writeString(logs.resolve("latest.log"), "mc-e2e startup: first-frame 27 ms after launch\n"
                + "[INFO] Using graphics backend Vulkan, using drivers: 1.4.351 NVIDIA 617.42\n"
                + "[INFO] SDL revision: SDL-3.4.14-62f10da\n"
                + "[INFO] Using graphics backend Vulkan, using drivers: private-value\n"
                + "Authorization: Bearer private-value /private-value C:\\private-value\n".repeat(30));
        System.exit(23);
    }
}
