package ch.blw.agate.user.soap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.blw.agate.common.exceptions.ExternalServiceUnavailableException;
import ch.blw.agate.common.exceptions.ExternalWebServiceException;
import ch.blw.agate.user.dto.TvdUserDto;
import ch.blw.agate.user.soap.generated.AdminService;
import ch.blw.agate.user.soap.generated.BusinessException;
import ch.blw.agate.user.soap.generated.QueryUsersResponse;
import ch.blw.agate.user.soap.generated.User;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.Unmarshaller;
import jakarta.xml.soap.SOAPFactory;
import jakarta.xml.ws.WebServiceException;
import jakarta.xml.ws.soap.SOAPFaultException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import javax.xml.namespace.QName;
import javax.xml.transform.stream.StreamSource;
import org.apache.cxf.transport.http.HTTPException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AgateUserQueryServiceTest {

  @Test
  void buildQuery_setsNumRecordsAndUser() {
    var query = AgateUserQueryService.buildQuery();

    assertThat(query.getNumRecords()).isEqualTo(AgateUserQueryService.DEFAULT_NUM_RECORDS);
    assertThat(query.getUser()).isNotNull();
  }

  @Test
  void toDto_mapsUserFields() {
    TvdUserDto dto = AgateUserQueryService.toDto(user("3365033", "Ramon", "Rüfenacht", "184723"));

    assertThat(dto).isEqualTo(new TvdUserDto("3365033", "Ramon", "Rüfenacht", "184723", "Default"));
  }

  @Test
  void queryUsers_mapsClientResponseToDtos() throws Exception {
    AdminService client = mock(AdminService.class);
    when(client.queryUsers(any()))
        .thenReturn(List.of(user("3365033", "Ramon", "Rüfenacht", "184723"), user("9811215", "David", "Oberli", "184724")));

    List<TvdUserDto> dtos = new AgateUserQueryService(client).queryUsers();

    assertThat(dtos).extracting(TvdUserDto::loginId).containsExactly("3365033", "9811215");
    assertThat(dtos).extracting(TvdUserDto::name).containsExactly("Rüfenacht", "Oberli");
  }

  @Test
  void queryUsers_wrapsSoapFaultInExternalWebServiceException() throws Exception {
    AdminService client = mock(AdminService.class);
    when(client.queryUsers(any())).thenThrow(new BusinessException("boom"));
    AgateUserQueryService service = new AgateUserQueryService(client);

    assertThatThrownBy(service::queryUsers).isInstanceOf(ExternalWebServiceException.class);
  }

  /** Whatever fails in the SOAP call, it leaves the client as one of the two exceptions the central handler maps. */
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

  @Test
  void buildGetByLoginId_addsLoginIds() {
    var get = AgateUserQueryService.buildGetByLoginId(List.of("3365033", "9811215"));

    assertThat(get.getLoginIds()).containsExactly("3365033", "9811215");
  }

  @Test
  void buildGetByLoginId_withNull_yieldsEmptyLoginIds() {
    assertThat(AgateUserQueryService.buildGetByLoginId(null).getLoginIds()).isEmpty();
  }

  @Test
  void getUsersByLoginId_mapsClientResponseToDtos() throws Exception {
    AdminService client = mock(AdminService.class);
    when(client.getUsersByLoginId(any()))
        .thenReturn(List.of(user("3365033", "Ramon", "Rüfenacht", "184723")));

    List<TvdUserDto> dtos = new AgateUserQueryService(client).getUsersByLoginId(List.of("3365033"));

    assertThat(dtos).extracting(TvdUserDto::loginId).containsExactly("3365033");
    assertThat(dtos).extracting(TvdUserDto::name).containsExactly("Rüfenacht");
  }

  @Test
  void getUsersByLoginId_wrapsSoapFaultInExternalWebServiceException() throws Exception {
    AdminService client = mock(AdminService.class);
    when(client.getUsersByLoginId(any())).thenThrow(new BusinessException("boom"));
    AgateUserQueryService service = new AgateUserQueryService(client);

    assertThatThrownBy(() -> service.getUsersByLoginId(List.of("3365033")))
        .isInstanceOf(ExternalWebServiceException.class);
  }

  @Test
  void toDto_mapsUnmarshalledResponseFromSampleXml() throws Exception {
    List<User> users = unmarshalSampleResponse().getReturn();

    List<TvdUserDto> dtos = users.stream().map(AgateUserQueryService::toDto).toList();

    assertThat(dtos).containsExactly(
        new TvdUserDto("3365033", "Ramon", "Rüfenacht", "184723", "Default"),
        new TvdUserDto("9811215", "David", "Oberli", "184724", "Default"));
  }

  private static User user(String loginId, String firstName, String name, String extId) {
    User user = new User();
    user.setLoginId(loginId);
    user.setFirstName(firstName);
    user.setName(name);
    user.setExtId(extId);
    user.setClientName("Default");
    return user;
  }

  private QueryUsersResponse unmarshalSampleResponse() throws Exception {
    JAXBContext context = JAXBContext.newInstance(QueryUsersResponse.class);
    Unmarshaller unmarshaller = context.createUnmarshaller();
    try (InputStream xml = getClass().getResourceAsStream("/soap/queryUsersResponse-sample.xml")) {
      JAXBElement<QueryUsersResponse> element = unmarshaller.unmarshal(new StreamSource(xml), QueryUsersResponse.class);
      return element.getValue();
    }
  }
}
