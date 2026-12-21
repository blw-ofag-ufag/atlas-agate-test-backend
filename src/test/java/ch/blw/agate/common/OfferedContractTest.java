package ch.blw.agate.common;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.test.junit.QuarkusTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * The OpenAPI spec this backend offers, compared against a committed reference (testing: contract tests), so an
 * unintended change turns red.
 *
 * <p>After an intended change, rewrite the reference with
 * {@code ./mvnw test -Dtest=OfferedContractTest -Dcontract.update=true} and review its diff in the PR.</p>
 */
@QuarkusTest
class OfferedContractTest {

  private static final Path OPENAPI = Path.of("src/test/resources/contract/agate-test-api.json");
  private static final boolean UPDATE = Boolean.getBoolean("contract.update");
  private static final ObjectMapper JSON = JsonMapper.builder()
      .enable(SerializationFeature.INDENT_OUTPUT)
      .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
      .build();

  @Test
  void openApiSpec_matchesTheReference() throws IOException {
    String spec = given().queryParam("format", "json").when().get("/q/openapi")
        .then().statusCode(200).extract().asString();

    compare(JSON.writeValueAsString(JSON.treeToValue(withoutVolatileParts(JSON.readTree(spec)), Object.class)));
  }

  /** The version moves with every release; the Keycloak address of the test run is random. */
  private static JsonNode withoutVolatileParts(JsonNode spec) {
    ((ObjectNode) spec.path("info")).remove("version");
    ((ObjectNode) spec).remove("servers");
    spec.path("components").path("securitySchemes")
        .forEach(scheme -> ((ObjectNode) scheme).put("openIdConnectUrl", "OIDC-DISCOVERY-URL"));
    return spec;
  }

  /** Compares and writes with LF line ends, as Git checks the reference out; Jackson writes CRLF on Windows. */
  private static void compare(String generated) throws IOException {
    String actual = generated.replace("\r\n", "\n");
    if (UPDATE) {
      Files.createDirectories(OPENAPI.getParent());
      Files.writeString(OPENAPI, actual);
    }
    // Kept for a diff against the reference when they differ.
    Path written = Path.of("target/contract").resolve(OPENAPI.getFileName());
    Files.createDirectories(written.getParent());
    Files.writeString(written, actual);
    assertThat(actual)
        .as("%s changed; if intended, rewrite it with -Dcontract.update=true and review the diff", OPENAPI)
        .isEqualTo(Files.readString(OPENAPI));
  }
}
