package ch.blw.agate.tvd.dto;

import lombok.Builder;

@Builder
public record TvdUserDto(String loginId, String firstName, String name, String extId, String clientName) {
}
