package ch.blw.agate.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.blw.agate.common.dto.ExceptionDto;
import ch.blw.agate.common.dto.ExceptionEnum;
import ch.blw.agate.common.dto.ExternalServiceExceptionDto;
import ch.blw.agate.common.exceptions.ExternalWebServiceException;
import ch.blw.agate.common.utils.RecordingLogHandler;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.validation.ValidationException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.xml.soap.SOAPException;
import jakarta.xml.soap.SOAPFactory;
import jakarta.xml.ws.WebServiceException;
import jakarta.xml.ws.soap.SOAPFaultException;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import javax.xml.namespace.QName;
import org.jboss.logmanager.Level;
import org.jboss.logmanager.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ExceptionHandlerTest {

  private static final String TEST_TRACE_ID = "00000000000000000000000000000abc";

  private static final Logger LOGGER = Logger.getLogger(ExceptionHandler.class.getName());

  private final RecordingLogHandler logHandler =
      new RecordingLogHandler(rec -> rec.getLoggerName().equals(ExceptionHandler.class.getName()));
  private ExceptionHandler exceptionHandler;
  private Scope spanScope;

  @BeforeEach
  void setUp() {
    LOGGER.addHandler(logHandler);
    exceptionHandler = new ExceptionHandler();
    // Activate a span with a known trace id so ExceptionHandler#currentTraceId() has something to read.
    SpanContext spanContext = SpanContext.create(
        TEST_TRACE_ID, "0000000000000abc", TraceFlags.getSampled(), TraceState.getDefault());
    spanScope = Span.wrap(spanContext).makeCurrent();
  }

  @AfterEach
  void tearDown() {
    spanScope.close();
    LOGGER.removeHandler(logHandler);
  }

  @ParameterizedTest(name = "handleAll, debug={0}")
  @ValueSource(booleans = {false, true})
  void handleAll(boolean debug) {
    exceptionHandler.returnDebug = debug;
    RuntimeException ex = new RuntimeException("something went wrong");

    Response response = exceptionHandler.handleAll(ex);
    ExceptionDto dto = (ExceptionDto) response.getEntity();

    assertThat(response.getStatus())
        .isEqualTo(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode());
    assertThat(dto.message()).isEqualTo("An error occurred");
    assertThat(dto.type()).isEqualTo(ExceptionEnum.GENERIC);
    assertThat(dto.traceId()).isEqualTo(TEST_TRACE_ID);

    if (debug) {
      assertThat(dto.debugMessage()).isEqualTo("something went wrong");
    } else {
      assertThat(dto.debugMessage()).isNull();
    }
  }

  @ParameterizedTest(name = "handleConstraintViolation, debug={0}")
  @ValueSource(booleans = {false, true})
  void handleConstraintViolation(boolean debug) {
    exceptionHandler.returnDebug = debug;

    ConstraintViolation<?> violation01 =
        mockConstraintViolation("test-property-01", "must not be null");
    ConstraintViolation<?> violation02 =
        mockConstraintViolation("test-property-02", "must be greater than 0");
    ConstraintViolationException ex =
        new ConstraintViolationException(Set.of(violation01, violation02));

    Response response = exceptionHandler.handleConstraintViolation(ex);
    ExceptionDto dto = (ExceptionDto) response.getEntity();

    assertThat(response.getStatus())
        .isEqualTo(Response.Status.BAD_REQUEST.getStatusCode());
    assertThat(dto.message()).isEqualTo("Validation failed");
    assertThat(dto.type()).isEqualTo(ExceptionEnum.GENERIC);

    if (debug) {
      assertThat(dto.debugMessage()).isEqualTo(
          "test-property-01: must not be null, test-property-02: must be greater than 0");
    } else {
      assertThat(dto.debugMessage()).isNull();
    }
  }

  @ParameterizedTest(name = "handleNotFound, debug={0}")
  @ValueSource(booleans = {false, true})
  void handleNotFound(boolean debug) {
    exceptionHandler.returnDebug = debug;
    NotFoundException exception = new NotFoundException("object not found");

    Response response = exceptionHandler.handleNotFound(exception);
    ExceptionDto dto = (ExceptionDto) response.getEntity();

    assertThat(response.getStatus())
        .isEqualTo(Response.Status.NOT_FOUND.getStatusCode());
    assertThat(dto.message()).isEqualTo("NOT_FOUND");
    assertThat(dto.type()).isEqualTo(ExceptionEnum.GENERIC);
    assertThat(dto.traceId()).isEqualTo(TEST_TRACE_ID);

    if (debug) {
      assertThat(dto.debugMessage()).isEqualTo("object not found");
    } else {
      assertThat(dto.debugMessage()).isNull();
    }
  }

  @ParameterizedTest(name = "handleWebAppException, debug={0}")
  @ValueSource(booleans = {false, true})
  void handleWebAppException(boolean debug) {
    exceptionHandler.returnDebug = debug;
    WebApplicationException exception = new WebApplicationException("access denied");

    Response response = exceptionHandler.handleWebAppException(exception);
    ExceptionDto dto = (ExceptionDto) response.getEntity();

    assertThat(response.getStatus())
        .isEqualTo(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode());
    assertThat(dto.message()).isEqualTo("Web exception");
    assertThat(dto.type()).isEqualTo(ExceptionEnum.GENERIC);
    assertThat(dto.traceId()).isEqualTo(TEST_TRACE_ID);

    if (debug) {
      assertThat(dto.debugMessage()).isEqualTo("access denied");
    } else {
      assertThat(dto.debugMessage()).isNull();
    }
  }

  /** A rejected request is no defect of the system; a server error is. */
  @ParameterizedTest(name = "handleWebAppException, status {0} -> {1}")
  @CsvSource({"400, WARN", "403, WARN", "500, ERROR", "503, ERROR"})
  void handleWebAppException_logsByStatus(int status, String level) {
    Response response = exceptionHandler.handleWebAppException(new WebApplicationException(status));

    assertThat(response.getStatus()).isEqualTo(status);
    assertThat(logHandler.getRecords()).singleElement()
        .satisfies(rec -> assertThat(rec.getLevel()).isEqualTo(Level.parse(level)));
  }

  @Test
  void handleIllegalStateException_logsAnError() {
    exceptionHandler.handleIllegalStateException(new IllegalStateException("invariant broken"));

    assertThat(logHandler.getRecords()).singleElement()
        .satisfies(rec -> assertThat(rec.getLevel()).isEqualTo(Level.ERROR));
  }

  static Stream<Arguments> badRequestHandlers() {
    return Stream.of(
        Arguments.of("ValidationException", (Function<ExceptionHandler, Response>)
            h -> h.handleValidationException(new ValidationException("invalid"))),
        Arguments.of("MismatchedInputException", (Function<ExceptionHandler, Response>)
            h -> h.handleMismatchedInput(MismatchedInputException.from(null, String.class, "invalid"))),
        Arguments.of("IllegalArgumentException", (Function<ExceptionHandler, Response>)
            h -> h.handleIllegalArgumentException(new IllegalArgumentException("invalid"))),
        Arguments.of("IllegalStateException", (Function<ExceptionHandler, Response>)
            h -> h.handleIllegalStateException(new IllegalStateException("invalid"))));
  }

  @ParameterizedTest(name = "{0} -> 400")
  @MethodSource("badRequestHandlers")
  void badRequestHandlers(String name, Function<ExceptionHandler, Response> handler) {
    exceptionHandler.returnDebug = true;

    Response response = handler.apply(exceptionHandler);
    ExceptionDto dto = (ExceptionDto) response.getEntity();

    assertThat(response.getStatus()).isEqualTo(Response.Status.BAD_REQUEST.getStatusCode());
    assertThat(dto.message()).isEqualTo("An error occurred");
    assertThat(dto.debugMessage()).startsWith("invalid");
    assertThat(dto.traceId()).isEqualTo(TEST_TRACE_ID);
  }

  @ParameterizedTest(name = "handleExternalWebServiceException, debug={0}")
  @ValueSource(booleans = {false, true})
  void handleExternalWebServiceException(boolean debug) {
    exceptionHandler.returnDebug = debug;

    Response response = exceptionHandler.handleExternalWebServiceException(
        new ExternalWebServiceException("soap call failed"));
    ExternalServiceExceptionDto dto = (ExternalServiceExceptionDto) response.getEntity();

    assertThat(response.getStatus()).isEqualTo(Response.Status.BAD_GATEWAY.getStatusCode());
    assertThat(dto.message()).isEqualTo("External service failed");
    assertThat(dto.type()).isEqualTo(ExceptionEnum.EXTERNAL_SERVICE_ERROR);
    assertThat(dto.traceId()).isEqualTo(TEST_TRACE_ID);
    assertThat(dto.debugMessage()).isEqualTo(debug ? "soap call failed" : null);
  }

  @ParameterizedTest(name = "handleSoapFault, debug={0}")
  @ValueSource(booleans = {false, true})
  void handleSoapFault(boolean debug) throws SOAPException {
    exceptionHandler.returnDebug = debug;
    SOAPFaultException fault = new SOAPFaultException(
        SOAPFactory.newInstance().createFault("user store unavailable", new QName("Server")));

    Response response = exceptionHandler.handleSoapFault(fault);

    assertExternalServiceError(response, Response.Status.BAD_GATEWAY, "External service failed",
        debug ? "user store unavailable" : null);
  }

  @ParameterizedTest(name = "handleWebServiceException, debug={0}")
  @ValueSource(booleans = {false, true})
  void handleWebServiceException(boolean debug) {
    exceptionHandler.returnDebug = debug;

    Response response = exceptionHandler.handleWebServiceException(new WebServiceException("Could not send Message."));

    assertExternalServiceError(response, Response.Status.GATEWAY_TIMEOUT, "External service unavailable",
        debug ? "Could not send Message." : null);
  }

  private void assertExternalServiceError(Response response, Response.Status status, String message, String debugMessage) {
    ExternalServiceExceptionDto dto = (ExternalServiceExceptionDto) response.getEntity();

    assertThat(response.getStatus()).isEqualTo(status.getStatusCode());
    assertThat(dto.message()).isEqualTo(message);
    assertThat(dto.type()).isEqualTo(ExceptionEnum.EXTERNAL_SERVICE_ERROR);
    assertThat(dto.traceId()).isEqualTo(TEST_TRACE_ID);
    assertThat(dto.debugMessage()).isEqualTo(debugMessage);
    assertThat(logHandler.getRecords()).singleElement()
        .satisfies(rec -> assertThat(rec.getLevel()).isEqualTo(Level.ERROR));
  }

  @Test
  void givenNoActiveSpan_thenTraceIdIsNull() {
    spanScope.close();
    // An empty context has no valid span, so no trace id can be returned.
    spanScope = Context.root().makeCurrent();

    ExceptionDto dto = (ExceptionDto) exceptionHandler.handleAll(new RuntimeException("x")).getEntity();

    assertThat(dto.traceId()).isNull();
  }

  private ConstraintViolation<?> mockConstraintViolation(String path, String message) {
    ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
    Path propertyPath = mock(Path.class);
    when(violation.getPropertyPath()).thenReturn(propertyPath);
    when(propertyPath.toString()).thenReturn(path);
    when(violation.getMessage()).thenReturn(message);
    return violation;
  }
}
