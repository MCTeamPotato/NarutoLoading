package me.kall.narutoloading.core.util.log;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class NarutoLogger implements ILogger {
    private static final Logger LOGGER = LogManager.getLogger("NarutoLoading");

    @Override
    public void info(String message) {
        LOGGER.info(message);
    }

    @Override
    public void warn(String message) {
        LOGGER.warn(message);
    }

    @Override
    public void error(String message) {
        LOGGER.error(message);
    }

    @Override
    public void error(String message, Throwable throwable) {
        LOGGER.error(message, throwable);
    }

    @Override
    public void debug(String message) {
        LOGGER.debug(message);
    }

    @Override
    public void audit(String message) {
        LOGGER.info("[AUDIT] " + message);
    }
}
