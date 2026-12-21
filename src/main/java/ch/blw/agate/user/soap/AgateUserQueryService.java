package ch.blw.agate.user.soap;

import ch.blw.agate.common.exceptions.ExternalServiceUnavailableException;
import ch.blw.agate.common.exceptions.ExternalWebServiceException;
import ch.blw.agate.user.dto.TvdUserDto;
import ch.blw.agate.user.soap.generated.AdminService;
import ch.blw.agate.user.soap.generated.BusinessException;
import ch.blw.agate.user.soap.generated.TechnicalException;
import ch.blw.agate.user.soap.generated.User;
import ch.blw.agate.user.soap.generated.UserGetByLoginId;
import ch.blw.agate.user.soap.generated.UserQuery;
import io.quarkiverse.cxf.annotation.CXFClient;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.xml.ws.WebServiceException;
import jakarta.xml.ws.soap.SOAPFaultException;
import java.util.List;
import org.apache.cxf.transport.http.HTTPException;

@ApplicationScoped
public class AgateUserQueryService {

  static final int DEFAULT_NUM_RECORDS = 1000;

  private final AdminService adminService;

  @Inject
  public AgateUserQueryService(@CXFClient("adminService") AdminService adminService) {
    this.adminService = adminService;
  }

  public List<TvdUserDto> queryUsers() {
    return call("queryUsers", () -> adminService.queryUsers(buildQuery())).stream()
        .map(AgateUserQueryService::toDto).toList();
  }

  public List<TvdUserDto> getUsersByLoginId(List<String> loginIds) {
    return call("getUsersByLoginId", () -> adminService.getUsersByLoginId(buildGetByLoginId(loginIds))).stream()
        .map(AgateUserQueryService::toDto).toList();
  }

  /**
   * Translates every failure of the call into an exception that no longer looks like SOAP: an answer of agate-backend (a fault, or a
   * refusal such as 401 that CXF reports as {@link HTTPException}) or of the token server is an error of the external service; no
   * answer at all means it is unavailable.
   */
  private static <T> T call(String operation, SoapCall<T> call) {
    try {
      return call.call();
    } catch (BusinessException | TechnicalException | SOAPFaultException e) {
      throw new ExternalWebServiceException("Agate SOAP " + operation + " answered with a fault", e);
    } catch (WebServiceException e) {
      HTTPException refusal = refusalOf(e);
      if (refusal != null) {
        throw new ExternalWebServiceException(
            "Agate SOAP " + operation + " refused with HTTP " + refusal.getResponseCode(), refusal.getResponseCode(), e);
      }
      throw new ExternalServiceUnavailableException("Agate SOAP " + operation + " got no answer", e);
    }
  }

  private static HTTPException refusalOf(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof HTTPException refusal) {
        return refusal;
      }
    }
    return null;
  }

  @FunctionalInterface
  private interface SoapCall<T> {

    T call() throws BusinessException, TechnicalException;
  }

  static UserQuery buildQuery() {
    UserQuery query = new UserQuery();
    query.setNumRecords(DEFAULT_NUM_RECORDS);
    query.setUser(new User());
    return query;
  }

  static UserGetByLoginId buildGetByLoginId(List<String> loginIds) {
    UserGetByLoginId get = new UserGetByLoginId();
    if (loginIds != null) {
      get.getLoginIds().addAll(loginIds);
    }
    return get;
  }

  static TvdUserDto toDto(User user) {
    return TvdUserDto.builder()
        .loginId(user.getLoginId())
        .firstName(user.getFirstName())
        .name(user.getName())
        .extId(user.getExtId())
        .clientName(user.getClientName())
        .build();
  }
}
