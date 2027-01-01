package org.apache.logging.log4j;

import android.util.Log;
import org.apache.logging.log4j.util.Supplier;

class AndroidLog4jLogger implements Logger {
    private final String name;
    private Level level = Level.DEBUG;

    AndroidLog4jLogger(String name) {
        this.name = name != null && !name.isEmpty() ? name : "Symja";
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Level getLevel() {
        return level;
    }

    @Override
    public boolean isTraceEnabled() { return false; }
    @Override
    public boolean isDebugEnabled() { return true; }
    @Override
    public boolean isInfoEnabled() { return true; }
    @Override
    public boolean isWarnEnabled() { return true; }
    @Override
    public boolean isErrorEnabled() { return true; }
    @Override
    public boolean isFatalEnabled() { return true; }

    private String format(String message, Object... params) {
        if (params == null || params.length == 0 || message == null) return String.valueOf(message);
        StringBuilder sb = new StringBuilder();
        int paramIdx = 0;
        int prevIdx = 0;
        int nextPlaceholder;
        while ((nextPlaceholder = message.indexOf("{}", prevIdx)) != -1 && paramIdx < params.length) {
            sb.append(message, prevIdx, nextPlaceholder);
            Object val = params[paramIdx++];
            try {
                sb.append(val);
            } catch (Throwable t) {
                sb.append("<format error>");
            }
            prevIdx = nextPlaceholder + 2;
        }
        sb.append(message.substring(prevIdx));
        return sb.toString();
    }

    private String formatSuppliers(String message, Supplier<?>... paramSuppliers) {
        if (paramSuppliers == null || paramSuppliers.length == 0) return message;
        Object[] args = new Object[paramSuppliers.length];
        for (int i = 0; i < paramSuppliers.length; i++) {
            try {
                args[i] = paramSuppliers[i] != null ? paramSuppliers[i].get() : null;
            } catch (Throwable t) {
                args[i] = "<supplier error>";
            }
        }
        return format(message, args);
    }

    private void logFormatted(int priority, String message, Object... params) {
        if (priority < 0) return;
        if (priority == Log.VERBOSE && !isTraceEnabled()) return;
        Throwable t = null;
        Object[] formatParams = params;
        if (params != null && params.length > 0 && params[params.length - 1] instanceof Throwable) {
            int placeholders = 0;
            if (message != null) {
                int idx = 0;
                while ((idx = message.indexOf("{}", idx)) != -1) {
                    placeholders++;
                    idx += 2;
                }
            }
            if (params.length > placeholders) {
                t = (Throwable) params[params.length - 1];
                formatParams = new Object[params.length - 1];
                System.arraycopy(params, 0, formatParams, 0, params.length - 1);
            }
        }
        logInternal(priority, format(message, formatParams), t);
    }

    private int toAndroidPriority(Level level) {
        if (level == null || level.intLevel() <= Level.OFF.intLevel()) return -1;
        if (level.intLevel() <= Level.FATAL.intLevel()) return Log.ASSERT;
        if (level.intLevel() <= Level.ERROR.intLevel()) return Log.ERROR;
        if (level.intLevel() <= Level.WARN.intLevel()) return Log.WARN;
        if (level.intLevel() <= Level.INFO.intLevel()) return Log.INFO;
        if (level.intLevel() <= Level.DEBUG.intLevel()) return Log.DEBUG;
        return isTraceEnabled() ? Log.VERBOSE : -1;
    }

    private void logInternal(int priority, String msg, Throwable t) {
        if (priority < 0) return;
        if (priority == Log.VERBOSE && !isTraceEnabled()) return;
        try {
            if (t != null) {
                Log.println(priority, name, (msg != null ? msg : "") + '\n' + Log.getStackTraceString(t));
            } else {
                Log.println(priority, name, msg != null ? msg : "null");
            }
        } catch (Throwable ignored) {
            if (priority >= Log.WARN) {
                System.err.println("[" + name + "] " + msg);
                if (t != null) t.printStackTrace(System.err);
            }
        }
    }

    // trace
    @Override public void trace(String message) { if (isTraceEnabled()) logInternal(Log.VERBOSE, message, null); }
    @Override public void trace(String message, Object p0) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0); }
    @Override public void trace(String message, Object p0, Object p1) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1); }
    @Override public void trace(String message, Object p0, Object p1, Object p2) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2); }
    @Override public void trace(String message, Object p0, Object p1, Object p2, Object p3) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2, p3); }
    @Override public void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2, p3, p4); }
    @Override public void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2, p3, p4, p5); }
    @Override public void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2, p3, p4, p5, p6); }
    @Override public void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2, p3, p4, p5, p6, p7); }
    @Override public void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2, p3, p4, p5, p6, p7, p8); }
    @Override public void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9); }
    @Override public void trace(String message, Object... params) { if (isTraceEnabled()) logFormatted(Log.VERBOSE, message, params); }
    @Override public void trace(String message, Throwable t) { if (isTraceEnabled()) logInternal(Log.VERBOSE, message, t); }
    @Override public void trace(Object message) { if (isTraceEnabled()) trace(String.valueOf(message)); }
    @Override public void trace(Object message, Throwable t) { if (isTraceEnabled()) logInternal(Log.VERBOSE, String.valueOf(message), t); }

    // debug
    @Override public void debug(CharSequence message) { if (isDebugEnabled()) logInternal(Log.DEBUG, String.valueOf(message), null); }
    @Override public void debug(String message) { if (isDebugEnabled()) logInternal(Log.DEBUG, message, null); }
    @Override public void debug(String message, Object p0) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0); }
    @Override public void debug(String message, Object p0, Object p1) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1); }
    @Override public void debug(String message, Object p0, Object p1, Object p2) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2); }
    @Override public void debug(String message, Object p0, Object p1, Object p2, Object p3) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2, p3); }
    @Override public void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2, p3, p4); }
    @Override public void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2, p3, p4, p5); }
    @Override public void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2, p3, p4, p5, p6); }
    @Override public void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2, p3, p4, p5, p6, p7); }
    @Override public void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2, p3, p4, p5, p6, p7, p8); }
    @Override public void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9); }
    @Override public void debug(String message, Object... params) { if (isDebugEnabled()) logFormatted(Log.DEBUG, message, params); }
    @Override public void debug(String message, Supplier<?>... paramSuppliers) { if (isDebugEnabled()) logInternal(Log.DEBUG, formatSuppliers(message, paramSuppliers), null); }
    @Override public void debug(String message, Throwable t) { if (isDebugEnabled()) logInternal(Log.DEBUG, message, t); }
    @Override public void debug(Object message) { if (isDebugEnabled()) debug(String.valueOf(message)); }
    @Override public void debug(Object message, Throwable t) { if (isDebugEnabled()) logInternal(Log.DEBUG, String.valueOf(message), t); }

    // info
    @Override public void info(String message) { if (isInfoEnabled()) logInternal(Log.INFO, message, null); }
    @Override public void info(String message, Object p0) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0); }
    @Override public void info(String message, Object p0, Object p1) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1); }
    @Override public void info(String message, Object p0, Object p1, Object p2) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2); }
    @Override public void info(String message, Object p0, Object p1, Object p2, Object p3) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2, p3); }
    @Override public void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2, p3, p4); }
    @Override public void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2, p3, p4, p5); }
    @Override public void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2, p3, p4, p5, p6); }
    @Override public void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2, p3, p4, p5, p6, p7); }
    @Override public void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2, p3, p4, p5, p6, p7, p8); }
    @Override public void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) { if (isInfoEnabled()) logFormatted(Log.INFO, message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9); }
    @Override public void info(String message, Object... params) { if (isInfoEnabled()) logFormatted(Log.INFO, message, params); }
    @Override public void info(String message, Supplier<?>... paramSuppliers) { if (isInfoEnabled()) logInternal(Log.INFO, formatSuppliers(message, paramSuppliers), null); }
    @Override public void info(String message, Throwable t) { if (isInfoEnabled()) logInternal(Log.INFO, message, t); }
    @Override public void info(Object message) { if (isInfoEnabled()) info(String.valueOf(message)); }
    @Override public void info(Object message, Throwable t) { if (isInfoEnabled()) logInternal(Log.INFO, String.valueOf(message), t); }

    // warn
    @Override public void warn(String message) { logInternal(Log.WARN, message, null); }
    @Override public void warn(String message, Object p0) { logFormatted(Log.WARN, message, p0); }
    @Override public void warn(String message, Object p0, Object p1) { logFormatted(Log.WARN, message, p0, p1); }
    @Override public void warn(String message, Object p0, Object p1, Object p2) { logFormatted(Log.WARN, message, p0, p1, p2); }
    @Override public void warn(String message, Object p0, Object p1, Object p2, Object p3) { logFormatted(Log.WARN, message, p0, p1, p2, p3); }
    @Override public void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4) { logFormatted(Log.WARN, message, p0, p1, p2, p3, p4); }
    @Override public void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) { logFormatted(Log.WARN, message, p0, p1, p2, p3, p4, p5); }
    @Override public void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) { logFormatted(Log.WARN, message, p0, p1, p2, p3, p4, p5, p6); }
    @Override public void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) { logFormatted(Log.WARN, message, p0, p1, p2, p3, p4, p5, p6, p7); }
    @Override public void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) { logFormatted(Log.WARN, message, p0, p1, p2, p3, p4, p5, p6, p7, p8); }
    @Override public void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) { logFormatted(Log.WARN, message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9); }
    @Override public void warn(String message, Object... params) { logFormatted(Log.WARN, message, params); }
    @Override public void warn(String message, Throwable t) { logInternal(Log.WARN, message, t); }
    @Override public void warn(Object message) { warn(String.valueOf(message)); }
    @Override public void warn(Object message, Throwable t) { logInternal(Log.WARN, String.valueOf(message), t); }

    // error
    @Override public void error(String message) { logInternal(Log.ERROR, message, null); }
    @Override public void error(String message, Object p0) { logFormatted(Log.ERROR, message, p0); }
    @Override public void error(String message, Object p0, Object p1) { logFormatted(Log.ERROR, message, p0, p1); }
    @Override public void error(String message, Object p0, Object p1, Object p2) { logFormatted(Log.ERROR, message, p0, p1, p2); }
    @Override public void error(String message, Object p0, Object p1, Object p2, Object p3) { logFormatted(Log.ERROR, message, p0, p1, p2, p3); }
    @Override public void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4) { logFormatted(Log.ERROR, message, p0, p1, p2, p3, p4); }
    @Override public void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) { logFormatted(Log.ERROR, message, p0, p1, p2, p3, p4, p5); }
    @Override public void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) { logFormatted(Log.ERROR, message, p0, p1, p2, p3, p4, p5, p6); }
    @Override public void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) { logFormatted(Log.ERROR, message, p0, p1, p2, p3, p4, p5, p6, p7); }
    @Override public void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) { logFormatted(Log.ERROR, message, p0, p1, p2, p3, p4, p5, p6, p7, p8); }
    @Override public void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) { logFormatted(Log.ERROR, message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9); }
    @Override public void error(String message, Object... params) { logFormatted(Log.ERROR, message, params); }
    @Override public void error(String message, Throwable t) { logInternal(Log.ERROR, message, t); }
    @Override public void error(Object message) { error(String.valueOf(message)); }
    @Override public void error(Object message, Throwable t) { logInternal(Log.ERROR, String.valueOf(message), t); }

    // fatal
    @Override public void fatal(String message) { logInternal(Log.ASSERT, message, null); }
    @Override public void fatal(String message, Object p0) { logFormatted(Log.ASSERT, message, p0); }
    @Override public void fatal(String message, Object p0, Object p1) { logFormatted(Log.ASSERT, message, p0, p1); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2) { logFormatted(Log.ASSERT, message, p0, p1, p2); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2, Object p3) { logFormatted(Log.ASSERT, message, p0, p1, p2, p3); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4) { logFormatted(Log.ASSERT, message, p0, p1, p2, p3, p4); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) { logFormatted(Log.ASSERT, message, p0, p1, p2, p3, p4, p5); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) { logFormatted(Log.ASSERT, message, p0, p1, p2, p3, p4, p5, p6); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) { logFormatted(Log.ASSERT, message, p0, p1, p2, p3, p4, p5, p6, p7); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) { logFormatted(Log.ASSERT, message, p0, p1, p2, p3, p4, p5, p6, p7, p8); }
    @Override public void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) { logFormatted(Log.ASSERT, message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9); }
    @Override public void fatal(String message, Object... params) { logFormatted(Log.ASSERT, message, params); }
    @Override public void fatal(String message, Throwable t) { logInternal(Log.ASSERT, message, t); }
    @Override public void fatal(Object message) { fatal(String.valueOf(message)); }
    @Override public void fatal(Object message, Throwable t) { logInternal(Log.ASSERT, String.valueOf(message), t); }

    // log
    @Override
    public void log(Level level, String message) {
        logInternal(toAndroidPriority(level), message, null);
    }
    @Override public void log(Level level, String message, Object p0) { logFormatted(toAndroidPriority(level), message, p0); }
    @Override public void log(Level level, String message, Object p0, Object p1) { logFormatted(toAndroidPriority(level), message, p0, p1); }
    @Override public void log(Level level, String message, Object p0, Object p1, Object p2) { logFormatted(toAndroidPriority(level), message, p0, p1, p2); }
    @Override public void log(Level level, String message, Object p0, Object p1, Object p2, Object p3) { logFormatted(toAndroidPriority(level), message, p0, p1, p2, p3); }
    @Override public void log(Level level, String message, Object... params) { logFormatted(toAndroidPriority(level), message, params); }
    @Override
    public void log(Level level, String message, Throwable t) {
        logInternal(toAndroidPriority(level), message, t);
    }
    @Override
    public void log(Level level, Object message) {
        log(level, String.valueOf(message));
    }
    @Override
    public void log(Level level, Object message, Throwable t) {
        logInternal(toAndroidPriority(level), String.valueOf(message), t);
    }
    @Override
    public void log(Level level, Supplier<?> messageSupplier) {
        int prio = toAndroidPriority(level);
        if (prio < 0 || messageSupplier == null) return;
        logInternal(prio, String.valueOf(messageSupplier.get()), null);
    }
}
