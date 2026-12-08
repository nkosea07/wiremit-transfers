package com.wiremit.transfers.health;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record HealthResponse(String status, String detail) {

    static HealthResponse ok() {
        return new HealthResponse("ok", null);
    }

    static HealthResponse error(String detail) {
        return new HealthResponse("error", detail);
    }
}
