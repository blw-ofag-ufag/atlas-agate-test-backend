package ch.blw.agate.common.filters;

import static io.quarkiverse.loggingjson.providers.KeyValueStructuredArgument.kv;

import io.quarkus.vertx.web.RouteFilter;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.http.HttpMethod;
import io.vertx.ext.web.RoutingContext;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Logs incoming requests and outgoing responses of the REST API before the security check, so a rejected request (401) is logged too.
 * No bodies: no endpoint of this API accepts one.
 *
 * <p>Each detail is emitted as a dedicated JSON property via {@code kv(...)} structured arguments,
 * keeping the log message itself clean.</p>
 */

@Slf4j
public class PreSecurityLogFilter {
  private static final String START_TIME_KEY = "request.startTime";
  private static final List<String> URIS_TO_APPLY = List.of("/api");
  public static final String OPERATION = "operation";
  public static final String METHOD = "method";
  public static final String URI = "uri";
  public static final String CONTENT_TYPE = "contentType";
  public static final String STATUS = "status";
  public static final String DURATION = "duration";

  @ConfigProperty(name = "quarkus.http.root-path", defaultValue = "")
  String contextRoot;

  private String getUriWithQuery(RoutingContext ctx) {
    String path = ctx.request().path();
    String query = ctx.request().query();
    return (query != null && !query.isEmpty()) ? path + "?" + query : path;
  }

  @RouteFilter(1500)
  void logRequests(RoutingContext ctx) {
    if (logEnabled(ctx)) {
      long startTime = System.currentTimeMillis();
      ctx.put(START_TIME_KEY, startTime);
      String uriWithQuery = getUriWithQuery(ctx);
      String method = ctx.request().method().name();

      log.info("rest.request {} {}",
          method,
          uriWithQuery,
          kv(OPERATION, "rest.request"),
          kv(METHOD, method),
          kv(URI, uriWithQuery),
          kv(CONTENT_TYPE, getContentType(ctx)));
      logResponse(ctx);
    }
    ctx.next();
  }

  private void logResponse(RoutingContext ctx) {
    ctx.addBodyEndHandler(v -> {
      int status = ctx.response().getStatusCode();
      Long startTime = ctx.get(START_TIME_KEY);
      long duration = startTime != null ? System.currentTimeMillis() - startTime : -1;
      String uriWithQuery = getUriWithQuery(ctx);
      String method = ctx.request().method().name();

      log.info("rest.response {} {} -> {} ({} ms)",
          method,
          uriWithQuery,
          status,
          duration,
          kv(OPERATION, "rest.response"),
          kv(METHOD, method),
          kv(URI, uriWithQuery),
          kv(STATUS, status),
          kv(DURATION, duration));
    });
  }

  private String getContentType(RoutingContext ctx) {
    return Optional.ofNullable(ctx.request().getHeader(HttpHeaders.CONTENT_TYPE)).orElse("");
  }

  boolean logEnabled(RoutingContext ctx) {
    if (!log.isInfoEnabled()) {
      return false;
    }
    if (!applyFilterForPath(ctx.request().path())) {
      return false;
    }
    if (HttpMethod.OPTIONS.name().equals(ctx.request().method().name())) {
      return log.isTraceEnabled();
    }
    return log.isDebugEnabled() || log.isTraceEnabled() || log.isInfoEnabled();
  }

  private boolean applyFilterForPath(String path) {
    return URIS_TO_APPLY.stream()
        .anyMatch(uri -> path.startsWith(contextRoot + uri));
  }

}
