package ch.blw.agate.common;


import ch.blw.agate.common.dto.ExceptionDto;
import ch.blw.agate.common.dto.ExceptionEnum;
import ch.blw.agate.common.dto.ExternalServiceExceptionDto;
import ch.blw.agate.common.exceptions.ExternalWebServiceException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ValidationException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.xml.ws.WebServiceException;
import jakarta.xml.ws.soap.SOAPFaultException;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

/**
 * Handles exceptions throughout the application and returns appropriate HTTP responses with detailed messages.
 *
 * @CommentLastReviewed 2025-08-25
 */

@ApplicationScoped
@Slf4j
public class ExceptionHandler {

  private static final String DEFAULT_EXCEPTION_MESSAGE = "An error occurred";

  @ConfigProperty(name = "atlas.exception-handling.return-debug", defaultValue = "false")
  boolean returnDebug;

  @ServerExceptionMapper(Throwable.class)
  public Response handleAll(Throwable ex) {
    log.error("Exception: {}", ex.getMessage(), ex);
    return Response.status(Status.INTERNAL_SERVER_ERROR)
        .entity(createResponse(DEFAULT_EXCEPTION_MESSAGE, ex.getMessage()))
        .build();
  }

  @ServerExceptionMapper(ValidationException.class)
  public Response handleValidationException(ValidationException ex) {
    log.warn("ValidationException: {}", ex.getMessage(), ex);
    return Response.status(Status.BAD_REQUEST)
        .entity(createResponse(DEFAULT_EXCEPTION_MESSAGE, ex.getMessage()))
        .build();
  }

  @ServerExceptionMapper(MismatchedInputException.class)
  public Response handleMismatchedInput(MismatchedInputException ex) {
    log.warn("MismatchedInputException: {}", ex.getMessage(), ex);
    return Response.status(Status.BAD_REQUEST)
        .entity(createResponse(DEFAULT_EXCEPTION_MESSAGE, ex.getMessage()))
        .build();
  }


  @ServerExceptionMapper(IllegalArgumentException.class)
  public Response handleIllegalArgumentException(IllegalArgumentException ex) {
    log.warn("IllegalArgumentException: {}", ex.getMessage(), ex);
    return Response.status(Status.BAD_REQUEST)
        .entity(createResponse(DEFAULT_EXCEPTION_MESSAGE, ex.getMessage()))
        .build();
  }

  /** 400 by the api-design status table, but logged as an error: here a broken invariant, never bad input. */
  @ServerExceptionMapper(IllegalStateException.class)
  public Response handleIllegalStateException(IllegalStateException ex) {
    log.error("IllegalStateException: {}", ex.getMessage(), ex);
    return Response.status(Status.BAD_REQUEST)
        .entity(createResponse(DEFAULT_EXCEPTION_MESSAGE, ex.getMessage()))
        .build();
  }


  @ServerExceptionMapper(ConstraintViolationException.class)
  public Response handleConstraintViolation(ConstraintViolationException ex) {
    String violations = ex.getConstraintViolations().stream()
        .map(violation -> violation.getPropertyPath().toString() + ": " + violation.getMessage())
        .sorted()
        .collect(Collectors.joining(", "));

    log.warn("ConstraintViolationException, violations: {}, exception: {}", violations,
        ex.getMessage());
    return Response.status(Status.BAD_REQUEST).entity(
        createResponse("Validation failed", violations)).build();
  }

  @ServerExceptionMapper(NotFoundException.class)
  public Response handleNotFound(NotFoundException ex) {
    log.warn("NotFoundException: {}", ex.getMessage(), ex);
    return Response.status(Status.NOT_FOUND)
        .entity(createResponse("NOT_FOUND", ex.getMessage()))
        .build();
  }

  /** Keeps the exception's status; only a server error is logged as an error, a rejected request as a warning. */
  @ServerExceptionMapper(WebApplicationException.class)
  public Response handleWebAppException(WebApplicationException ex) {
    int status = ex.getResponse().getStatus();
    if (status >= Status.INTERNAL_SERVER_ERROR.getStatusCode()) {
      log.error("WebApplicationException: {}", ex.getMessage(), ex);
    } else {
      log.warn("WebApplicationException: {}", ex.getMessage(), ex);
    }
    return Response.status(status)
        .entity(createResponse("Web exception", ex.getMessage()))
        .build();
  }


  @ServerExceptionMapper(ExternalWebServiceException.class)
  public Response handleExternalWebServiceException(ExternalWebServiceException ex) {
    log.error("ExternalWebServiceException: {}", ex.getMessage(), ex);
    return Response.status(Status.BAD_GATEWAY)
        .entity(createExternalServiceFailedResponse("External service failed", 0, ex.getMessage()))
        .build();
  }

  /** The SOAP call got an answer, but a fault: from agate-backend, or the token server refused the client's token request. */
  @ServerExceptionMapper(SOAPFaultException.class)
  public Response handleSoapFault(SOAPFaultException ex) {
    log.error("SOAPFaultException: {}", ex.getMessage(), ex);
    return Response.status(Status.BAD_GATEWAY)
        .entity(createExternalServiceFailedResponse("External service failed", 0, ex.getMessage()))
        .build();
  }

  /** The SOAP call got no answer at all: connection refused, timeout, unknown host. */
  @ServerExceptionMapper(WebServiceException.class)
  public Response handleWebServiceException(WebServiceException ex) {
    log.error("WebServiceException: {}", ex.getMessage(), ex);
    return Response.status(Status.GATEWAY_TIMEOUT)
        .entity(createExternalServiceFailedResponse("External service unavailable", 0, ex.getMessage()))
        .build();
  }

  private ExceptionDto createResponse(String message, String debugMessage) {
    return createResponse(message, debugMessage, ExceptionEnum.GENERIC);
  }

  private ExceptionDto createResponse(String message, String debugMessage, ExceptionEnum type) {
    var errorBuilder = ExceptionDto.builder()
        .message(message)
        .type(type)
        .traceId(currentTraceId());
    if (returnDebug) {
      errorBuilder.debugMessage(debugMessage);
    }
    return errorBuilder.build();
  }

  private ExternalServiceExceptionDto createExternalServiceFailedResponse(String message, int status, String debugMessage) {
    var errorBuilder = ExternalServiceExceptionDto.builder()
        .message(message)
        .status(status)
        .type(ExceptionEnum.EXTERNAL_SERVICE_ERROR)
        .traceId(currentTraceId());
    if (returnDebug) {
      errorBuilder.debugMessage(debugMessage);
    }
    return errorBuilder.build();
  }

  /**
   * Returns the OpenTelemetry trace id of the current request, or {@code null} when no valid span is
   * active. This is the same id that appears as {@code traceId} in the logs, letting a client-facing
   * error be correlated with the server-side trace.
   */
  private String currentTraceId() {
    SpanContext spanContext = Span.current().getSpanContext();
    return spanContext.isValid() ? spanContext.getTraceId() : null;
  }

}
