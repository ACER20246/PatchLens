package com.github.acer20246.patchlenscore.repository;

import com.github.acer20246.patchlenscore.repository.dto.RepositoryDTO;
import com.github.acer20246.patchlenscore.repository.service.RepositoryService;
import com.github.acer20246.patchlenscore.repository.vo.RepositoryVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/repository")
@Slf4j
public class RepositoryController {

    private final RepositoryService repositoryService;

    @PostMapping
    public RepositoryVO createRepository(@RequestBody @Valid RepositoryDTO repositoryDTO) {
        // 实现创建仓库的逻辑
        log.info("Creating repository: {}", repositoryDTO);
        return repositoryService.createRepository(repositoryDTO);
    }
}
