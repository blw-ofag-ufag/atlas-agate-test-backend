package integration.testutils;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * Stands in for the SOAP API of agate-backend: answers {@code queryUsers} and {@code getUsersByLoginId} with the samples under
 * {@code soap/}, with a SOAP fault once {@link #answerWithFault()} is set, or refuses like agate-backend's HTTP security once
 * {@link #refuseWith(int)} is set. Like agate-backend it refuses a request without a bearer token with 401; any other unexpected
 * request gets a plain 500, so it fails the test.
 */
public class SoapStub {

  private static final String PATH = "/backend/soap/AdminService/v1_44";
  private static final String ENVELOPE = "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>%s"
      + "</soap:Body></soap:Envelope>";
  private static final String FAULT = "<soap:Fault><faultcode>soap:Server</faultcode><faultstring>user store unavailable</faultstring>"
      + "</soap:Fault>";

  private final HttpServer server;
  private volatile String lastTraceparent;
  private volatile String lastBody;
  private volatile boolean fault;
  private volatile int refusalStatus;

  public SoapStub() {
    try {
      server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    server.createContext(PATH, this::handle);
  }

  void start() {
    server.start();
  }

  void stop() {
    server.stop(0);
  }

  String url() {
    return "http://localhost:" + server.getAddress().getPort() + PATH;
  }

  /** Back to answering normally, with no request seen. */
  public void reset() {
    fault = false;
    refusalStatus = 0;
    lastTraceparent = null;
    lastBody = null;
  }

  public void answerWithFault() {
    fault = true;
  }

  /** Answers every request with this HTTP status and no body, as agate-backend does for a token it rejects (401) or a missing role. */
  public void refuseWith(int status) {
    refusalStatus = status;
  }

  /** The {@code traceparent} header of the last request, or {@code null}. */
  public String lastTraceparent() {
    return lastTraceparent;
  }

  /** The SOAP envelope of the last request, or {@code null}. */
  public String lastBody() {
    return lastBody;
  }

  private void handle(HttpExchange exchange) throws IOException {
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    lastTraceparent = exchange.getRequestHeaders().getFirst("traceparent");
    lastBody = body;
    String authorization = exchange.getRequestHeaders().getFirst("Authorization");
    if (!"POST".equals(exchange.getRequestMethod())) {
      respond(exchange, 500, "text/plain", "unexpected request");
    } else if (authorization == null || !authorization.startsWith("Bearer ")) {
      respond(exchange, 401, "text/plain", "");
    } else if (refusalStatus != 0) {
      respond(exchange, refusalStatus, "text/plain", "");
    } else if (fault) {
      respond(exchange, 500, "text/xml", ENVELOPE.formatted(FAULT));
    } else if (body.contains("queryUsers>")) {
      respond(exchange, 200, "text/xml", ENVELOPE.formatted(sample("queryUsersResponse")));
    } else if (body.contains("getUsersByLoginId>")) {
      respond(exchange, 200, "text/xml", ENVELOPE.formatted(sample("getUsersByLoginIdResponse")));
    } else {
      respond(exchange, 500, "text/plain", "unexpected request");
    }
  }

  private static String sample(String response) throws IOException {
    try (InputStream sample = SoapStub.class.getResourceAsStream("/soap/" + response + "-sample.xml")) {
      return new String(sample.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static void respond(HttpExchange exchange, int status, String contentType, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=UTF-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }
}
