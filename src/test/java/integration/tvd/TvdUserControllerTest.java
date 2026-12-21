package integration.tvd;

import static integration.testutils.TestUserEnum.EINWILLIGER_ERIKA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import ch.blw.agate.common.dto.ExceptionEnum;
import ch.blw.agate.common.utils.LogUtil;
import ch.blw.agate.tvd.controller.TvdUserController;
import integration.testutils.AuthTestUtils;
import integration.testutils.SoapStub;
import integration.testutils.SoapStubResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The TVD endpoints through the real SOAP client, against a stub of agate-backend and with real tokens from the Keycloak Dev Service. */
@QuarkusTest
@QuarkusTestResource(SoapStubResource.class)
class TvdUserControllerTest {

  private static final String USERS = TvdUserController.PATH + "/users";
  private static final String USERS_BY_LOGIN_ID = USERS + "/by-login-id";
  // Names of soap/queryUsersResponse-sample.xml.
  private static final String[] PERSONAL_DATA = {"Rüfenacht", "Oberli"};
  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

  SoapStub soapStub;

  @BeforeEach
  void resetStub() {
    soapStub.reset();
  }

  @Test
  void givenTraceparent_whenQueryUsers_thenUsersReturnedAndSoapRequestContinuesTheTrace() {
    AuthTestUtils.requestAsPlaywrightClient()
        .header("traceparent", "00-" + TRACE_ID + "-00f067aa0ba902b7-01")
        .when().get(USERS)
        .then().statusCode(200)
        .body("loginId", hasItems("3365033", "9811215"))
        .body("name", hasItems("Rüfenacht", "Oberli"));

    assertThat(soapStub.lastTraceparent()).startsWith("00-" + TRACE_ID + "-");
  }

  @Test
  void givenLoginId_whenGetUsersByLoginId_thenItIsSentAndTheUserReturned() {
    AuthTestUtils.requestAsPlaywrightClient()
        .queryParam("loginId", "3365033")
        .when().get(USERS_BY_LOGIN_ID)
        .then().statusCode(200)
        .body("loginId", contains("3365033"));

    assertThat(soapStub.lastBody()).contains(">3365033<");
  }

  @Test
  void givenSoapFault_whenQueryUsers_thenBadGatewayWithoutDetails() {
    soapStub.answerWithFault();

    AuthTestUtils.requestAsPlaywrightClient()
        .when().get(USERS)
        .then().statusCode(502)
        .body("type", is(ExceptionEnum.EXTERNAL_SERVICE_ERROR.name()))
        .body("debugMessage", nullValue());
  }

  @Test
  void givenRefusalByAgateBackend_whenQueryUsers_thenBadGatewayWithItsStatus() {
    soapStub.refuseWith(401);

    AuthTestUtils.requestAsPlaywrightClient()
        .when().get(USERS)
        .then().statusCode(502)
        .body("status", is(401))
        .body("debugMessage", nullValue());
  }

  /** At least one login ID, none blank; checked before agate-backend is called. */
  @ParameterizedTest
  @ValueSource(strings = {"", "?loginId=", "?loginId=3365033&loginId=%20"})
  void givenNoOrBlankLoginId_whenGetUsersByLoginId_thenBadRequest(String query) {
    AuthTestUtils.requestAsPlaywrightClient()
        .urlEncodingEnabled(false)
        .when().get(USERS_BY_LOGIN_ID + query)
        .then().statusCode(400);

    assertThat(soapStub.lastBody()).isNull();
  }

  /** The users of a response carry personal data; it reaches no log, even with every log level raised. */
  @Test
  void givenEveryLogLevelRaised_whenQueryUsers_thenNoPersonalDataIsLogged() {
    String[] body = new String[1];
    List<String> logged = LogUtil.logEverythingWhile(() -> body[0] = AuthTestUtils.requestAsPlaywrightClient()
        .when().get(USERS)
        .then().statusCode(200).extract().asString());

    assertThat(body[0]).as("names in the response").contains(PERSONAL_DATA);
    assertThat(logged).noneMatch(message -> Arrays.stream(PERSONAL_DATA).anyMatch(message::contains));
  }

  @ParameterizedTest
  @ValueSource(strings = {USERS, USERS_BY_LOGIN_ID})
  void givenUserWithoutTestsupportRole_thenForbidden(String path) {
    AuthTestUtils.requestAs(EINWILLIGER_ERIKA)
        .when().get(path)
        .then().statusCode(403);
  }

  @ParameterizedTest
  @ValueSource(strings = {USERS, USERS_BY_LOGIN_ID})
  void givenNoToken_thenUnauthorized(String path) {
    RestAssured.given()
        .when().get(path)
        .then().statusCode(401);
  }
}
