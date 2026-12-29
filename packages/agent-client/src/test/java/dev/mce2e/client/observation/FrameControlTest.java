package dev.mce2e.client.observation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringWriter;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.WriterAppender;
import org.junit.jupiter.api.Test;

class FrameControlTest {
    @Test
    void onlyFirstLoadCompletionLogsResourcesReady() {
        var output = new StringWriter();
        var appender = WriterAppender.newBuilder().setName("startup").setTarget(output).build();
        var logger = (Logger) LogManager.getLogger(StartupLog.class);
        var previous = logger.getLevel();
        appender.start();
        logger.addAppender(appender);
        try {
            logger.setLevel(Level.INFO);
            FrameControl.resourcesReady(StartupLog::mark);
            assertEquals(1, markers(output));
            FrameControl.resourcesReady(StartupLog::mark);
            FrameControl.resourcesReady(StartupLog::mark);
            assertEquals(1, markers(output));
        } finally {
            logger.setLevel(previous);
            logger.removeAppender(appender);
            appender.stop();
        }
    }

    private static long markers(StringWriter output) {
        return output.toString().lines().filter(line -> line.contains("mc-e2e startup: resources-ready ")).count();
    }
}
