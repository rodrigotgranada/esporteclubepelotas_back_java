package com.esporteclubepelotas.api.modules.poll.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.poll.dto.PollDto;
import com.esporteclubepelotas.api.modules.poll.dto.PollVoteRecordDto;
import com.esporteclubepelotas.api.modules.poll.dto.VotePollDto;
import com.esporteclubepelotas.api.modules.poll.entity.Poll;
import com.esporteclubepelotas.api.modules.poll.entity.PollOption;
import com.esporteclubepelotas.api.modules.poll.entity.PollVote;
import com.esporteclubepelotas.api.modules.poll.repository.PollOptionRepository;
import com.esporteclubepelotas.api.modules.poll.repository.PollRepository;
import com.esporteclubepelotas.api.modules.poll.repository.PollVoteRepository;
import com.esporteclubepelotas.api.modules.setting.entity.Setting;
import com.esporteclubepelotas.api.modules.setting.repository.SettingRepository;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PollServiceTest {

    @Mock
    private PollRepository pollRepository;
    @Mock
    private PollOptionRepository pollOptionRepository;
    @Mock
    private PollVoteRepository pollVoteRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private SettingRepository settingRepository;
    @Mock
    private PortalWebSocketHandler webSocketHandler;

    private PollVoterIdentityHelper identityHelper;
    private PollService pollService;

    private UUID pollId;
    private UUID optionId;
    private Poll openPoll;
    private PollOption optionA;

    @BeforeEach
    void setUp() {
        identityHelper = new PollVoterIdentityHelper();
        pollService = new PollService(
                pollRepository,
                pollOptionRepository,
                pollVoteRepository,
                userRepository,
                settingRepository,
                webSocketHandler,
                identityHelper
        );

        pollId = UUID.randomUUID();
        optionId = UUID.randomUUID();
        openPoll = Poll.builder()
                .id(pollId)
                .title("Melhor em campo?")
                .onlyMembers(false)
                .requireIdentification(false)
                .active(true)
                .build();
        optionA = PollOption.builder()
                .id(optionId)
                .poll(openPoll)
                .title("Camisa 10")
                .votesCount(0)
                .displayOrder(1)
                .build();
        openPoll.setOptions(List.of(optionA));
    }

    @Test
    void vote_publicVisitorBlockedWhenPublicAuthEnabled() {
        when(pollRepository.findByIdWithOptions(pollId)).thenReturn(Optional.of(openPoll));
        when(pollOptionRepository.findById(optionId)).thenReturn(Optional.of(optionA));
        when(settingRepository.findFirstByOrderByIdAsc())
                .thenReturn(Optional.of(Setting.builder().publicAuthEnabled(true).build()));

        VotePollDto dto = VotePollDto.builder().optionId(optionId).build();

        assertThrows(BusinessException.class, () ->
                pollService.vote(pollId, dto, null, "tokenHash1", List.of("tokenHash1"), "ipHash1"));
        verify(pollVoteRepository, never()).save(any());
    }

    @Test
    void vote_publicVisitorBlockedOnMembersOnlyPollEvenWhenPublicAuthDisabled() {
        openPoll.setOnlyMembers(true);
        when(pollRepository.findByIdWithOptions(pollId)).thenReturn(Optional.of(openPoll));
        when(pollOptionRepository.findById(optionId)).thenReturn(Optional.of(optionA));
        when(settingRepository.findFirstByOrderByIdAsc())
                .thenReturn(Optional.of(Setting.builder().publicAuthEnabled(false).build()));

        VotePollDto dto = VotePollDto.builder().optionId(optionId).build();

        assertThrows(BusinessException.class, () ->
                pollService.vote(pollId, dto, null, "tokenHash1", List.of("tokenHash1"), "ipHash1"));
        verify(pollVoteRepository, never()).save(any());
    }

    @Test
    void vote_openPollRequiringIdentificationRejectsBlankName() {
        openPoll.setRequireIdentification(true);
        when(pollRepository.findByIdWithOptions(pollId)).thenReturn(Optional.of(openPoll));
        when(pollOptionRepository.findById(optionId)).thenReturn(Optional.of(optionA));
        when(settingRepository.findFirstByOrderByIdAsc())
                .thenReturn(Optional.of(Setting.builder().publicAuthEnabled(false).build()));

        VotePollDto dto = VotePollDto.builder().optionId(optionId).voterName(" ").build();

        assertThrows(BusinessException.class, () ->
                pollService.vote(pollId, dto, null, "tokenHash1", List.of("tokenHash1"), "ipHash1"));
        verify(pollVoteRepository, never()).save(any());
    }

    @Test
    void vote_openPollSavesIdentifiedVoteAndEnforcesIpAndBrowserLimits() {
        openPoll.setRequireIdentification(true);
        when(pollRepository.findByIdWithOptions(pollId)).thenReturn(Optional.of(openPoll));
        when(pollOptionRepository.findById(optionId)).thenReturn(Optional.of(optionA));
        when(settingRepository.findFirstByOrderByIdAsc())
                .thenReturn(Optional.of(Setting.builder().publicAuthEnabled(false).build()));
        when(pollVoteRepository.findFirstByPollIdAndVoterTokenHashIn(pollId, List.of("tokenHash1")))
                .thenReturn(Optional.empty());
        when(pollVoteRepository.countByPollIdAndVoterIpHashAndUserIdIsNull(pollId, "ipHash1"))
                .thenReturn(4L);

        VotePollDto dto = VotePollDto.builder()
                .optionId(optionId)
                .voterName("  João   da Silva ")
                .build();

        PollDto result = pollService.vote(pollId, dto, null, "tokenHash1", List.of("tokenHash1"), "ipHash1");
        assertNotNull(result);

        ArgumentCaptor<PollVote> captor = ArgumentCaptor.forClass(PollVote.class);
        verify(pollVoteRepository).save(captor.capture());
        PollVote savedVote = captor.getValue();
        assertNull(savedVote.getUserId());
        assertEquals("PUBLIC", savedVote.getUserRole());
        assertEquals("João da Silva", savedVote.getVoterName());
        assertEquals("tokenHash1", savedVote.getVoterTokenHash());
        assertEquals("ipHash1", savedVote.getVoterIpHash());
        verify(pollOptionRepository).incrementVoteCount(optionId);
    }

    @Test
    void vote_openPollBlocksSecondVoteFromSameBrowserAndSixthFromSameIp() {
        when(pollRepository.findByIdWithOptions(pollId)).thenReturn(Optional.of(openPoll));
        when(pollOptionRepository.findById(optionId)).thenReturn(Optional.of(optionA));
        when(settingRepository.findFirstByOrderByIdAsc())
                .thenReturn(Optional.of(Setting.builder().publicAuthEnabled(false).build()));
        when(pollVoteRepository.findFirstByPollIdAndVoterTokenHashIn(pollId, List.of("tokenHash1")))
                .thenReturn(Optional.of(PollVote.builder().id(UUID.randomUUID()).optionId(optionId).build()));

        VotePollDto dto = VotePollDto.builder().optionId(optionId).build();

        assertThrows(BusinessException.class, () ->
                pollService.vote(pollId, dto, null, "tokenHash1", List.of("tokenHash1"), "ipHash1"));

        when(pollVoteRepository.findFirstByPollIdAndVoterTokenHashIn(pollId, List.of("tokenHash2")))
                .thenReturn(Optional.empty());
        when(pollVoteRepository.countByPollIdAndVoterIpHashAndUserIdIsNull(pollId, "ipHash1"))
                .thenReturn(5L);

        assertThrows(BusinessException.class, () ->
                pollService.vote(pollId, dto, null, "tokenHash2", List.of("tokenHash2"), "ipHash1"));
    }

    @Test
    void listVotesAdmin_returnsResolvedDisplayNameAndAnonymousFallback() {
        when(pollRepository.findByIdWithOptions(pollId)).thenReturn(Optional.of(openPoll));
        when(pollVoteRepository.findByPollIdOrderByCreatedAtDesc(pollId)).thenReturn(List.of(
                PollVote.builder()
                        .id(UUID.randomUUID())
                        .optionId(optionId)
                        .userRole("PUBLIC")
                        .voterName("Maria Lobão")
                        .createdAt(Instant.now())
                        .build(),
                PollVote.builder()
                        .id(UUID.randomUUID())
                        .optionId(optionId)
                        .userRole("PUBLIC")
                        .voterName(null)
                        .createdAt(Instant.now())
                        .build()
        ));

        List<PollVoteRecordDto> records = pollService.listVotesAdmin(pollId);

        assertEquals(2, records.size());
        assertEquals("Maria Lobão", records.get(0).getVoterDisplayName());
        assertFalse(records.get(0).isAnonymous());
        assertEquals("Torcedor Anônimo", records.get(1).getVoterDisplayName());
        assertTrue(records.get(1).isAnonymous());
    }
}
