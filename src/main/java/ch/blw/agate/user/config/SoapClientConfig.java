package ch.blw.agate.user.config;

import io.quarkus.arc.Unremovable;
import io.smallrye.config.ConfigMapping;

/**
 * Target of the Agate SOAP client and the server it gets its token from. Not read in code: the CXF and OIDC client keys refer to it
 * (see application.yml), since Quarkus treats theirs as optional and a missing stage value would go unnoticed until the first call.
 * {@link Unremovable} makes Quarkus validate it at startup although nothing injects it. Can go once quarkus-cxf and quarkus-oidc-client
 * reject an unresolved endpoint and auth-server URL themselves.
 */
@Unremovable
@ConfigMapping(prefix = "atlas.soap-client")
public interface SoapClientConfig {

  /** Address of the AdminService endpoint of agate-backend. */
  String endpointUrl();

  /** Keycloak realm URL the client-credentials token is requested from. */
  String tokenServerUrl();
}
