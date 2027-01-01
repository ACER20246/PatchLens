package com.github.acer20246.patchlenscore.repository.service;

import com.github.acer20246.patchlenscore.repository.dto.RepositoryDTO;
import com.github.acer20246.patchlenscore.repository.mapper.RepositoryMapper;
import com.github.acer20246.patchlenscore.repository.messaging.RepoSyncProducer;
import com.github.acer20246.patchlenscore.repository.messaging.SyncTrigger;
import entity.Repository;
import enums.ErrorCode;
import enums.Platform;
import enums.SyncStatus;
import exception.BizException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RepositoryServiceTest {
    private final RepositoryMapper mapper = mock(RepositoryMapper.class);
    private final RepoSyncProducer producer = mock(RepoSyncProducer.class);
    private final RepositoryService service = new RepositoryService(mapper, producer);
    private final RepositoryDTO request = new RepositoryDTO("https://github.com/Owner/Demo.git");

    @Test
    void registersNormalizedRepositoryAndSchedulesInitialSync() {
        when(mapper.insert(any(Repository.class))).thenAnswer(call -> {
            call.getArgument(0, Repository.class).setId(7L);
            return 1;
        });

        var result = service.createRepository(request);

        assertThat(result.platform()).isEqualTo(Platform.GITHUB);
        assertThat(result.owner()).isEqualTo("owner");
        assertThat(result.name()).isEqualTo("demo");
        assertThat(result.syncStatus()).isEqualTo(SyncStatus.INIT);
        verify(producer).sendRepoSyncMessage(7L, SyncTrigger.REGISTER, false);
    }

    @Test
    void rejectsUntrustedHostBeforePersistence() {
        var invalid = new RepositoryDTO("https://github.com.example.org/owner/demo");
        assertThatIllegalArgumentException().isThrownBy(() -> service.createRepository(invalid));
        verifyNoInteractions(mapper, producer);
    }

    @Test
    void existingRepositoryIsNotInsertedAgain() {
        when(mapper.exists(any())).thenReturn(true);
        assertRegistrationConflict();
        verify(mapper, never()).insert(any(Repository.class));
    }

    @Test
    void concurrentDuplicateInsertReturnsConflict() {
        when(mapper.insert(any(Repository.class))).thenThrow(new DuplicateKeyException("duplicate"));
        assertRegistrationConflict();
    }

    private void assertRegistrationConflict() {
        assertThatExceptionOfType(BizException.class).isThrownBy(() -> service.createRepository(request))
                .satisfies(error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verifyNoInteractions(producer);
    }

    @Test
    void manualSyncForwardsForceFlag() {
        when(mapper.selectById(7L)).thenReturn(Repository.builder().id(7L).build());

        service.triggerManualSync(7L, true);

        verify(producer).sendRepoSyncMessage(7L, SyncTrigger.MANUAL, true);
    }

    @Test
    void missingRepositoryCannotBeSynced() {
        assertThatExceptionOfType(BizException.class).isThrownBy(() -> service.triggerManualSync(7L, true))
                .satisfies(error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verifyNoInteractions(producer);
    }
}
