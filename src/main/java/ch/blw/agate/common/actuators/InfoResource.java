package ch.blw.agate.common.actuators;

import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** Application name and version, read by the test frontend's footer; public on purpose. */
@Path(InfoResource.PATH)
@Tag(name = "Info", description = "Provides the application name and version")
@PermitAll
@RequiredArgsConstructor
public class InfoResource {
  public static final String PATH = "/q/info";
  @ConfigProperty(name = "quarkus.application.name")
  String appName;

  @ConfigProperty(name = "quarkus.application.version", defaultValue = "dev")
  String version;

  @GET
  @Operation(operationId = "getInfo", description = "Returns the application name and version.")
  @Produces(MediaType.APPLICATION_JSON)
  public Map<String, String> info() {
    Map<String, String> info = new HashMap<>();
    info.put("appName", appName);
    info.put("version", version);
    return info;
  }
}
