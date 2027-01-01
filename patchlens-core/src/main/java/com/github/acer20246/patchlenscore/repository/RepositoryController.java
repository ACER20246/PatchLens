package com.github.acer20246.patchlenscore.repository;

import com.github.acer20246.patchlenscore.repository.dto.RepositoryDTO;
import com.github.acer20246.patchlenscore.repository.service.RepositoryService;
import com.github.acer20246.patchlenscore.repository.vo.RepositoryVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 仓库控制器，处理与仓库相关的 HTTP 请求。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/repos")
@Slf4j
public class RepositoryController {

    private final RepositoryService repositoryService;

    @PostMapping
    public RepositoryVO createRepository(@RequestBody @Valid RepositoryDTO repositoryDTO) {
        // 实现创建仓库的逻辑
        log.info("创建仓库: {}", repositoryDTO);
        return repositoryService.createRepository(repositoryDTO);
    }

    @GetMapping
    public List<RepositoryVO> listRepositories() {
        log.info("列出所有仓库");
        return repositoryService.listRepositories();
    }

    @GetMapping("/{id}")
    public RepositoryVO getRepository(@PathVariable Long id) {
        log.info("获取仓库: {}", id);
        return repositoryService.getRepository(id);
    }


    @PostMapping("/{id}/sync")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RepositoryVO triggerSync(@PathVariable Long id,
                                    @RequestParam(name = "force", defaultValue = "false") boolean force) {
        log.info("Manual sync requested for repositoryId={}, force={}", id, force);
        return repositoryService.triggerManualSync(id, force);
    }
}
