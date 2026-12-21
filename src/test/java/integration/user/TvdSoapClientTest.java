package integration.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import ch.blw.agate.common.dto.ExceptionEnum;
import ch.blw.agate.common.utils.LogUtil;
import ch.blw.agate.user.controller.TvdUserController;
import integration.testutils.AuthTestUtils;
import integration.testutils.SoapStub;
import integration.testutils.SoapStubResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The SOAP client against a stub of agate-backend, with a real token from the Keycloak Dev Service. */
@QuarkusTest
@QuarkusTestResource(SoapStubResource.class)
class TvdSoapClientTest {

  // Names of soap/queryUsersResponse-sample.xml.
  private static final String[] PERSONAL_DATA = {"Rüfenacht", "Oberli"};
  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

  SoapStub soapStub;

  @BeforeEach
  void resetStub() {
    soapStub.reset();
  }

  @Test
  void givenTraceparent_whenQueryUsers_thenSoapRequestContinuesTheTrace() {
    AuthTestUtils.requestAsPlaywrightClient()
        .header("traceparent", "00-" + TRACE_ID + "-00f067aa0ba902b7-01")
        .when().get(TvdUserController.PATH + "/users")
        .then().statusCode(200)
        .body("loginId", hasItems("3365033", "9811215"));

    assertThat(soapStub.lastTraceparent()).startsWith("00-" + TRACE_ID + "-");
  }

  @Test
  void givenSoapFault_whenQueryUsers_thenBadGatewayWithoutDetails() {
    soapStub.answerWithFault();

    AuthTestUtils.requestAsPlaywrightClient()
        .when().get(TvdUserController.PATH + "/users")
        .then().statusCode(502)
        .body("type", is(ExceptionEnum.EXTERNAL_SERVICE_ERROR.name()))
        .body("debugMessage", nullValue());
  }

  @Test
  void givenRefusalByAgateBackend_whenQueryUsers_thenBadGatewayWithItsStatus() {
    soapStub.refuseWith(401);

    AuthTestUtils.requestAsPlaywrightClient()
        .when().get(TvdUserController.PATH + "/users")
        .then().statusCode(502)
        .body("status", is(401))
        .body("debugMessage", nullValue());
  }

  /** The users of a response carry personal data; it reaches no log, even with every log level raised. */
  @Test
  void givenEveryLogLevelRaised_whenQueryUsers_thenNoPersonalDataIsLogged() {
    String[] body = new String[1];
    List<String> logged = LogUtil.logEverythingWhile(() -> body[0] = AuthTestUtils.requestAsPlaywrightClient()
        .when().get(TvdUserController.PATH + "/users")
        .then().statusCode(200).extract().asString());

    assertThat(body[0]).as("names in the response").contains(PERSONAL_DATA);
    assertThat(logged).noneMatch(message -> Arrays.stream(PERSONAL_DATA).anyMatch(message::contains));
  }
}
