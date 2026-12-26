package com.esporteclubepelotas.api.modules.poll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePollDto {
    private String title;
    private String description;
    private Boolean onlyMembers;
    private Boolean requireIdentification;
    private Boolean active;
    private Instant startsAt;
    private Instant endsAt;
    private List<String> options;
}

