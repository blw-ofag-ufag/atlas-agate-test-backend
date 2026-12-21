package ch.blw.agate.common.exceptions;

/** An external service gave no answer at all: connection refused, timeout, unknown host. */
public class ExternalServiceUnavailableException extends RuntimeException {

  public ExternalServiceUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
