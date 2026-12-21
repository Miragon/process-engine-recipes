package io.miragon.miravelo.leasing.adapter.inbound.rest;

import io.miragon.miravelo.leasing.adapter.inbound.rest.model.CurrentUserDto;
import io.miragon.miravelo.leasing.adapter.inbound.rest.security.SignedInUser;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Who is signed in. The SPA calls it after the login, which also hands it a fresh CSRF token. */
@RestController
class CurrentUserController {

    @GetMapping("/api/me")
    @Operation(operationId = "currentUser", summary = "The signed-in user and their roles")
    CurrentUserDto currentUser(final Authentication user) {
        return new CurrentUserDto(SignedInUser.name(user).value(), SignedInUser.roles(user));
    }
}
