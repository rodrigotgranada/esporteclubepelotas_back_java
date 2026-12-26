package com.esporteclubepelotas.api.modules.poll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PollVoteRecordDto {
    private UUID id;
    private UUID optionId;
    private String optionTitle;
    private String voterDisplayName;
    private String voterOrigin;
    private boolean anonymous;
    private Instant createdAt;
}
