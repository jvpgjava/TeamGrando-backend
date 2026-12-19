package io.github.jvpgjava.teamgrando_archfixture.illegal.adapter.in.web.controller.v1;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public final class IllegalSwaggerControllerFixture {

    @Operation(summary = "Swagger annotation illegally placed on controller")
    @GetMapping("/api/v1/illegal-fixture")
    public String illegal() {
        return "illegal";
    }
}
