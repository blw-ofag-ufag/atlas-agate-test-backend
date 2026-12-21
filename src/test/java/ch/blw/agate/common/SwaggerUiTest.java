package ch.blw.agate.common;

import static io.restassured.RestAssured.given;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

/** Swagger UI is off by default; a stage switches it on. */
@QuarkusTest
class SwaggerUiTest {

  @Test
  void swaggerUi_isNotServedByDefault() {
    given().when().get("/q/swagger-ui/").then().statusCode(404);
  }
}
