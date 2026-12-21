package ch.blw.agate.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.blw.agate.tvd.service.SoapClientConfig;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.source.yaml.YamlConfigSource;
import io.smallrye.config.source.yaml.YamlConfigSourceLoader;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** The profile split of the configuration files, read as Quarkus reads them, without environment variables. */
class ProfileConfigTest {

  private static final String TLS_CONFIGURATION_NAME_KEY = "quarkus.oidc-client.tls.tls-configuration-name";
  private static final String SWAGGER_UI_ENABLED_KEY = "quarkus.swagger-ui.enabled";

  @Test
  void applicationYml_hasNoProfileBlockAndNoAddress() throws IOException {
    Map<String, String> properties = new YamlConfigSource(
        Thread.currentThread().getContextClassLoader().getResource("application.yml")).getProperties();

    assertThat(properties.keySet()).noneMatch(key -> key.startsWith("%"));
    assertThat(properties.values()).noneMatch(value -> value.contains("localhost") || value.matches("(?s).*https?://.*"));
  }

  @ParameterizedTest
  @CsvSource({"SOAP_ENDPOINT_URL, OIDC_CLIENT_AUTH_SERVER_URL", "OIDC_CLIENT_AUTH_SERVER_URL, SOAP_ENDPOINT_URL"})
  void prodWithoutSoapClientVariable_failsNamingIt(String missing, String set) {
    SmallRyeConfigBuilder builder = builder("prod").withDefaultValue(set, "https://agate.example");

    assertThatThrownBy(builder::build)
        .hasMessageContaining(missing)
        .hasMessageNotContaining(set);
  }

  /** Dev mode reaches agate-backend and the Keycloak Dev Service of the developer's machine. */
  @Test
  void devMode_targetsTheLocalBackendAndKeycloak() {
    SoapClientConfig soapClient = builder("dev").build().getConfigMapping(SoapClientConfig.class);

    assertThat(soapClient.endpointUrl()).startsWith("http://localhost:8901/");
    assertThat(soapClient.tokenServerUrl()).startsWith("http://localhost:9999/");
  }

  /** mTLS exists only on the stages; dev mode and tests fetch the SOAP token with a secret. */
  @ParameterizedTest
  @ValueSource(strings = {"dev", "test"})
  void devAndTest_fetchTheSoapTokenWithoutMtls(String profile) {
    assertThat(builder(profile).build().getConfigValue(TLS_CONFIGURATION_NAME_KEY).getRawValue()).isEmpty();
  }

  /** Off on a stage unless it switches it on; on in dev mode. */
  @ParameterizedTest
  @CsvSource({"prod, false", "dev, true"})
  void swaggerUi_isOnInDevModeOnly(String profile, boolean enabled) {
    assertThat(profileFiles(profile).build().getValue(SWAGGER_UI_ENABLED_KEY, Boolean.class)).isEqualTo(enabled);
  }

  // The YAML files of the profile on top of application.yml, mapped like at startup.
  private static SmallRyeConfigBuilder builder(String profile) {
    return profileFiles(profile).withMapping(SoapClientConfig.class);
  }

  private static SmallRyeConfigBuilder profileFiles(String profile) {
    return new SmallRyeConfigBuilder()
        .withProfile(profile)
        .addDefaultInterceptors()
        .withSources(new YamlConfigSourceLoader.InClassPath())
        // Published by the Keycloak Dev Service, which application-test.yml refers to; Quarkus itself is not booted here.
        .withDefaultValue("quarkus.oidc.auth-server-url", "http://localhost:8180/realms/agate");
  }
}
