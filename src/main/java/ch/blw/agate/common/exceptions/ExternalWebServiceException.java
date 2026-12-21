package ch.blw.agate.common.exceptions;

/**
 * Represents failures when interacting with external services. It conveys details for troubleshooting integrations.
 *
 * @CommentLastReviewed 2025-08-25
 */
public class ExternalWebServiceException extends RuntimeException {

  /** HTTP status the external service answered with, 0 if it answered with a fault in a regular response. */
  private final int upstreamStatus;

  public ExternalWebServiceException(String message, Throwable cause) {
    this(message, 0, cause);
  }

  public ExternalWebServiceException(String message, int upstreamStatus, Throwable cause) {
    super(message, cause);
    this.upstreamStatus = upstreamStatus;
  }

  public ExternalWebServiceException(String message) {
    super(message);
    this.upstreamStatus = 0;
  }

  public int getUpstreamStatus() {
    return upstreamStatus;
  }
}
