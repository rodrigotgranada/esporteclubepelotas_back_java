package com.esporteclubepelotas.api.modules.user.entity;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PhoneItem implements Serializable {
    private String number;

    @Builder.Default
    @JsonProperty("isWhatsapp")
    @JsonAlias({"whatsapp"})
    private boolean isWhatsapp = false;

    @Builder.Default
    @JsonProperty("isPrimary")
    @JsonAlias({"primary"})
    private boolean isPrimary = false;

    @Builder.Default
    @JsonProperty("isVerified")
    @JsonAlias({"verified"})
    private boolean isVerified = false;
}
