package integration.testutils;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.Map;

/** Points the SOAP client of every test at a {@link SoapStub}; a test gets it as a field of that type. */
public class SoapStubResource implements QuarkusTestResourceLifecycleManager {

  private final SoapStub stub = new SoapStub();

  @Override
  public Map<String, String> start() {
    stub.start();
    return Map.of("atlas.soap-client.endpoint-url", stub.url());
  }

  @Override
  public void stop() {
    stub.stop();
  }

  @Override
  public void inject(TestInjector testInjector) {
    testInjector.injectIntoFields(stub, new TestInjector.MatchesType(SoapStub.class));
  }
}
