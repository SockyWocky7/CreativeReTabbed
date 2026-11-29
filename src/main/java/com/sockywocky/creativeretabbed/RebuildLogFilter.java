package com.sockywocky.creativeretabbed;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.ParameterizedMessage;

public final class RebuildLogFilter extends AbstractFilter {

    // Constants
    private static final int MAX_REMEMBERED = 8192;
    private static final String OWN_PACKAGE = "com.sockywocky.creativeretabbed";

    // State
    private static final Map<String, Boolean> SEEN = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > MAX_REMEMBERED;
                }
            });
    private static volatile Thread passThread;
    private static int depth = 0;
    private static int dropped = 0;
    private static boolean installed = false;

    // Construction
    private RebuildLogFilter() {
        super(Filter.Result.NEUTRAL, Filter.Result.NEUTRAL);
    }

    // Installing the filter
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            if (LogManager.getContext(false) instanceof LoggerContext ctx) {
                RebuildLogFilter filter = new RebuildLogFilter();
                filter.start();
                ctx.getConfiguration().addFilter(filter);
                ctx.updateLoggers();
            }
        } catch (Throwable t) {
            ReTabbed.LOGGER.debug("[CRT] could not install the rebuild log filter", t);
        }
    }

    // Rebuild pass tracking
    public static void begin() {
        if (depth++ == 0) {
            passThread = Thread.currentThread();
            dropped = 0;
        }
    }

    public static void end() {
        if (depth == 0) {
            return;
        }
        if (--depth == 0) {
            passThread = null;
            if (dropped > 0) {
                ReTabbed.LOGGER.debug("[CRT] dropped {} log line(s) other mods repeated while their "
                        + "creative tabs were rebuilt", dropped);
            }
        }
    }

    // Filtering decisions
    private static Result check(Logger logger, Level level, String formatted, Throwable t) {
        if (passThread != Thread.currentThread() || level == null || !level.isMoreSpecificThan(Level.INFO)) {
            return Result.NEUTRAL;
        }
        String name = logger == null ? "" : logger.getName();
        if (name.startsWith(OWN_PACKAGE)) {
            return Result.NEUTRAL;
        }
        if (GuardLog.quiet() && name.startsWith("net.neoforged.fml")
                && formatted.startsWith("Exception caught during firing event")) {
            dropped++;
            return Result.DENY;
        }
        String key = name + '\u0000' + formatted + (t == null ? "" : '\u0000' + t.getClass().getName());
        if (SEEN.get(key) != null) {
            dropped++;
            return Result.DENY;
        }
        SEEN.put(key, Boolean.TRUE);
        return Result.NEUTRAL;
    }

    private static boolean inPass() {
        return passThread == Thread.currentThread();
    }

    // Log4j filter entry points
    @Override
    public Result filter(Logger logger, Level level, Marker marker, String msg, Object... params) {
        if (!inPass()) {
            return Result.NEUTRAL;
        }
        Throwable t = params != null && params.length > 0 && params[params.length - 1] instanceof Throwable th
                ? th : null;
        return check(logger, level, params == null || params.length == 0 ? msg
                : ParameterizedMessage.format(msg, params), t);
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, Object msg, Throwable t) {
        if (!inPass()) {
            return Result.NEUTRAL;
        }
        return check(logger, level, String.valueOf(msg), t);
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, Message msg, Throwable t) {
        if (!inPass() || msg == null) {
            return Result.NEUTRAL;
        }
        return check(logger, level, msg.getFormattedMessage(), t);
    }

    @Override
    public Result filter(LogEvent event) {
        return Result.NEUTRAL;
    }
}
