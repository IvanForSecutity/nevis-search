package com.nevis.client;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The limits keep search responses small, because they contain the whole client. */
public record CreateClientRequest(
        @NotBlank @Size(max = 200) String firstName,
        @NotBlank @Size(max = 200) String lastName,
        @NotBlank @Email String email,
        @Size(max = 5_000) String description,
        @Size(max = 20) List<@NotBlank @Size(max = 2_000) String> socialLinks) {
}
