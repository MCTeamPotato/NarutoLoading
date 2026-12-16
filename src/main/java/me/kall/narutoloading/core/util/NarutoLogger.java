package me.kall.narutoloading.core.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NarutoLogger implements ILogger {
    private static final Logger LOGGER = LoggerFactory.getLogger("NarutoLoading");

    @Override
    public void debug(String message, Object... arguments) { LOGGER.debug(message, arguments); }

    @Override
    public void info(String message, Object... arguments) { LOGGER.info(message, arguments); }

    @Override
    public void warn(String message, Object... arguments) { LOGGER.warn(message, arguments); }

    @Override
    public void error(String message, Object... arguments) { LOGGER.error(message, arguments); }

    @Override
    public void error(String message, Throwable throwable) { LOGGER.error(message, throwable); }
}
