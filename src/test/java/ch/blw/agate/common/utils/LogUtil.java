package ch.blw.agate.common.utils;

import io.quarkiverse.loggingjson.providers.KeyValueStructuredArgument;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.eclipse.microprofile.config.ConfigProvider;

public class LogUtil {

  /**
   * Extracts the {@code kv(...)} structured arguments of a captured log logRecord into a key/value map
   * by reading the {@code key}/{@code value} fields of each {@code KeyValueStructuredArgument}.
   */
  public static Map<String, Object> structuredFields(LogRecord logRecord) {
    var fields = new LinkedHashMap<String, Object>();
    Object[] params = logRecord.getParameters();
    if (params == null) {
      return fields;
    }
    for (Object param : params) {
      if (!(param instanceof KeyValueStructuredArgument kvArgument)) {
        continue;
      }
      try {
        var keyField = KeyValueStructuredArgument.class.getDeclaredField("key");
        var valueField = KeyValueStructuredArgument.class.getDeclaredField("value");
        keyField.setAccessible(true);
        valueField.setAccessible(true);
        fields.put(String.valueOf(keyField.get(kvArgument)), valueField.get(kvArgument));
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException("Cannot read structured argument", e);
      }
    }
    return fields;
  }

  private static final Pattern CONFIGURED_CATEGORY = Pattern.compile("quarkus\\.log\\.category\\.\"?([^\"]+)\"?\\.level");

  /**
   * Runs the action with every logger at {@code ALL}, also each category the configuration quiets, and returns the
   * formatted message of everything the application logged: what a stage would log with every level raised. The
   * test's own HTTP client (REST Assured, {@code org.apache.http}) is left out.
   */
  public static List<String> logEverythingWhile(Runnable action) {
    List<Logger> loggers = Stream.concat(Stream.of(""),
            StreamSupport.stream(ConfigProvider.getConfig().getPropertyNames().spliterator(), false)
                .map(CONFIGURED_CATEGORY::matcher)
                .filter(Matcher::matches)
                .map(matcher -> matcher.group(1)))
        .distinct()
        .map(Logger::getLogger)
        .toList();
    List<Level> previous = loggers.stream().map(Logger::getLevel).toList();
    RecordingLogHandler handler = new RecordingLogHandler(logRecord -> !String.valueOf(logRecord.getLoggerName()).startsWith("org.apache.http"));
    Logger root = Logger.getLogger("");
    loggers.forEach(logger -> logger.setLevel(Level.ALL));
    root.addHandler(handler);
    try {
      action.run();
    } finally {
      root.removeHandler(handler);
      for (int i = 0; i < loggers.size(); i++) {
        loggers.get(i).setLevel(previous.get(i));
      }
    }
    SimpleFormatter formatter = new SimpleFormatter();
    return handler.getRecords().stream().map(formatter::formatMessage).toList();
  }
}
