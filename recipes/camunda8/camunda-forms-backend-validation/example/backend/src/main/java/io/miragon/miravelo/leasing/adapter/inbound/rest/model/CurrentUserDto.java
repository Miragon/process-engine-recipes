package io.miragon.miravelo.leasing.adapter.inbound.rest.model;

import io.miragon.miravelo.leasing.config.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "CurrentUser")
public record CurrentUserDto(String username, List<Role> roles) {}
