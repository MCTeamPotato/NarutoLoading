package me.kall.narutoloading.core.util;

import me.kall.narutoloading.core.util.log.ILogger;
import me.kall.narutoloading.core.util.log.NarutoLog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NarutoLogTest {
    @Test
    void delegatesEveryLevelToTheConfiguredLogger() {
        RecordingLogger recording = new RecordingLogger();
        NarutoLog.setLogger(recording);

        try {
            NarutoLog.info("info");
            NarutoLog.warn("warn");
            NarutoLog.error("error");
            NarutoLog.debug("debug");
        } finally {
            NarutoLog.setLogger(new ILogger() {});
        }

        assertEquals("info|warn|error|debug|", recording.events.toString());
    }

    private static final class RecordingLogger implements ILogger {
        private final StringBuilder events = new StringBuilder();

        @Override
        public void info(String message) {
            this.events.append(message).append('|');
        }

        @Override
        public void warn(String message) {
            this.events.append(message).append('|');
        }

        @Override
        public void error(String message) {
            this.events.append(message).append('|');
        }

        @Override
        public void error(String message, Throwable throwable) {
            this.events.append(message).append('|');
        }

        @Override
        public void debug(String message) {
            this.events.append(message).append('|');
        }
    }
}
