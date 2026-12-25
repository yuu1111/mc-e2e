package dev.mce2e.protocol.golden;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Path;

public final class GoldenDiffMain {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private GoldenDiffMain() {}

    public static void main(String[] args) {
        Path golden = null;
        Path actual = null;
        Path diffOutput = null;
        int channelThreshold = GoldenDiff.DEFAULT_CHANNEL_THRESHOLD;
        double maxDiffPixelRatio = GoldenDiff.DEFAULT_MAX_DIFF_PIXEL_RATIO;
        try {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--golden" -> golden = Path.of(requireValue(args, ++i, arg));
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
            if (golden == null || actual == null) {
                throw new IllegalArgumentException("--golden and --actual are required");
            }
            GoldenDiff.Options options = new GoldenDiff.Options(channelThreshold, maxDiffPixelRatio);
            GoldenDiff.Result result = GoldenDiff.compare(golden, actual, options);
            if (diffOutput != null) {
                GoldenDiff.writeDiffImage(golden, actual, options, diffOutput);
            }
            System.out.println(GSON.toJson(result));
            System.exit(result.match() ? 0 : 1);
        } catch (Exception e) {
            System.err.println("golden-diff: " + e.getMessage());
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
        System.err.println("Usage: GoldenDiffMain --golden <png> --actual <png> "
                + "[--channel-threshold 8] [--max-diff-ratio 0.001] [--diff-out <png>]");
    }
}
