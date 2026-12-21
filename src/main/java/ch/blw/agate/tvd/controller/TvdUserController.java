package ch.blw.agate.tvd.controller;

import ch.blw.agate.common.dto.ExternalServiceExceptionDto;
import ch.blw.agate.tvd.dto.TvdUserDto;
import ch.blw.agate.tvd.service.AgateUserQueryService;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path(TvdUserController.PATH)
@Tag(name = "TVD Users", description = "Queries user data from the Agate SOAP API")
@RunOnVirtualThread
@RequiredArgsConstructor
@RolesAllowed(TvdUserController.TESTSUPPORT_ROLE)
public class TvdUserController {

  public static final String TESTSUPPORT_ROLE = "agate.Agate_Testsupport";

  public static final String PATH = "/api/tvd";

  private final AgateUserQueryService agateUserQueryService;

  @GET
  @Path("/users")
  @Operation(
      operationId = "queryTvdUsers",
      description = "Queries users from the Agate SOAP API (queryUsers) and returns them as DTOs.")
  @APIResponse(responseCode = "200", description = "OK",
      content = @Content(schema = @Schema(type = SchemaType.ARRAY, implementation = TvdUserDto.class)))
  @APIResponse(responseCode = "502", description = "agate-backend or the token server answered with an error",
      content = @Content(schema = @Schema(implementation = ExternalServiceExceptionDto.class)))
  @APIResponse(responseCode = "504", description = "agate-backend did not answer",
      content = @Content(schema = @Schema(implementation = ExternalServiceExceptionDto.class)))
  @Produces(MediaType.APPLICATION_JSON)
  public List<TvdUserDto> queryUsers() {
    return agateUserQueryService.queryUsers();
  }

  @GET
  @Path("/users/by-login-id")
  @Operation(
      operationId = "getTvdUsersByLoginId",
      description = "Fetches users from the Agate SOAP API (getUsersByLoginId) by loginId and returns them as DTOs.")
  @APIResponse(responseCode = "200", description = "OK",
      content = @Content(schema = @Schema(type = SchemaType.ARRAY, implementation = TvdUserDto.class)))
  @APIResponse(responseCode = "502", description = "agate-backend or the token server answered with an error",
      content = @Content(schema = @Schema(implementation = ExternalServiceExceptionDto.class)))
  @APIResponse(responseCode = "504", description = "agate-backend did not answer",
      content = @Content(schema = @Schema(implementation = ExternalServiceExceptionDto.class)))
  @Produces(MediaType.APPLICATION_JSON)
  public List<TvdUserDto> getUsersByLoginId(@QueryParam("loginId") @NotEmpty List<@NotBlank String> loginIds) {
    return agateUserQueryService.getUsersByLoginId(loginIds);
  }
}
