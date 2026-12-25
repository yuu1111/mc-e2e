package dev.mce2e.protocol.snapshot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Path;

public final class SnapshotDiffMain {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private SnapshotDiffMain() {}

    public static void main(String[] args) {
        Path snapshot = null;
        Path actual = null;
        Path diffOutput = null;
        int channelThreshold = SnapshotDiff.DEFAULT_CHANNEL_THRESHOLD;
        double maxDiffPixelRatio = SnapshotDiff.DEFAULT_MAX_DIFF_PIXEL_RATIO;
        try {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--snapshot" -> snapshot = Path.of(requireValue(args, ++i, arg));
                    case "--actual" -> actual = Path.of(requireValue(args, ++i, arg));
                    case "--diff-out" -> diffOutput = Path.of(requireValue(args, ++i, arg));
                    case "--channel-threshold" -> channelThreshold = Integer.parseInt(requireValue(args, ++i, arg));
                    case "--max-diff-ratio" -> maxDiffPixelRatio = Double.parseDouble(requireValue(args, ++i, arg));
                    case "--help", "-h" -> {
                        printUsage();
                        System.exit(0);
                    }
                    default -> throw new IllegalArgumentException("Unknown argument: " + arg);
                }
            }
            if (snapshot == null || actual == null) {
                throw new IllegalArgumentException("--snapshot and --actual are required");
            }
            SnapshotDiff.Options options = new SnapshotDiff.Options(channelThreshold, maxDiffPixelRatio);
            SnapshotDiff.Result result = SnapshotDiff.compare(snapshot, actual, options);
            if (diffOutput != null) {
                SnapshotDiff.writeDiffImage(snapshot, actual, options, diffOutput);
            }
            System.out.println(GSON.toJson(result));
            System.exit(result.match() ? 0 : 1);
        } catch (Exception e) {
            System.err.println("snapshot-diff: " + e.getMessage());
            printUsage();
            System.exit(2);
        }
    }

    private static String requireValue(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + flag);
        }
        return args[index];
    }

    private static void printUsage() {
        System.err.println("Usage: SnapshotDiffMain --snapshot <png> --actual <png> "
                + "[--channel-threshold 8] [--max-diff-ratio 0.001] [--diff-out <png>]");
    }
}
