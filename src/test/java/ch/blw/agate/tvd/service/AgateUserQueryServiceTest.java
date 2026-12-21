package ch.blw.agate.tvd.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.blw.agate.common.exceptions.ExternalServiceUnavailableException;
import ch.blw.agate.common.exceptions.ExternalWebServiceException;
import ch.blw.agate.tvd.generated.AdminService;
import ch.blw.agate.tvd.generated.BusinessException;
import jakarta.xml.soap.SOAPFactory;
import jakarta.xml.ws.WebServiceException;
import jakarta.xml.ws.soap.SOAPFaultException;
import java.net.ConnectException;
import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import javax.xml.namespace.QName;
import org.apache.cxf.transport.http.HTTPException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Whatever fails in the SOAP call leaves the client as one of the two exceptions the central handler maps; the happy path and a
 * refusal through the real client are in TvdUserControllerTest.
 */
class AgateUserQueryServiceTest {

  @Test
  void queryUsers_wrapsDeclaredFaultInExternalWebServiceException() throws Exception {
    AdminService client = mock(AdminService.class);
    when(client.queryUsers(any())).thenThrow(new BusinessException("boom"));
    AgateUserQueryService service = new AgateUserQueryService(client);

    assertThatThrownBy(service::queryUsers).isInstanceOf(ExternalWebServiceException.class);
  }

  @Test
  void getUsersByLoginId_wrapsDeclaredFaultInExternalWebServiceException() throws Exception {
    AdminService client = mock(AdminService.class);
    when(client.getUsersByLoginId(any())).thenThrow(new BusinessException("boom"));
    AgateUserQueryService service = new AgateUserQueryService(client);

    assertThatThrownBy(() -> service.getUsersByLoginId(List.of("3365033")))
        .isInstanceOf(ExternalWebServiceException.class);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("failures")
  void queryUsers_translatesFailures(String name, RuntimeException thrown, Class<?> expected, int upstreamStatus) throws Exception {
    AdminService client = mock(AdminService.class);
    when(client.queryUsers(any())).thenThrow(thrown);
    AgateUserQueryService service = new AgateUserQueryService(client);

    assertThatThrownBy(service::queryUsers)
        .isInstanceOf(expected)
        .satisfies(e -> {
          if (e instanceof ExternalWebServiceException refused) {
            assertThat(refused.getUpstreamStatus()).isEqualTo(upstreamStatus);
          }
        });
  }

  static Stream<Arguments> failures() throws Exception {
    return Stream.of(
        Arguments.of("undeclared fault", new SOAPFaultException(
            SOAPFactory.newInstance().createFault("user store unavailable", new QName("Server"))), ExternalWebServiceException.class, 0),
        Arguments.of("refused with 401", new WebServiceException("Could not send Message.",
            new HTTPException(401, "Unauthorized", URI.create("http://localhost/soap").toURL())), ExternalWebServiceException.class, 401),
        Arguments.of("no answer", new WebServiceException("Could not send Message.", new ConnectException("Connection refused")),
            ExternalServiceUnavailableException.class, 0));
  }
}
