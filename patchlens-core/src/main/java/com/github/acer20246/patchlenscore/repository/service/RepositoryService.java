package com.github.acer20246.patchlenscore.repository.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.github.acer20246.patchlenscore.repository.dto.RepositoryDTO;
import com.github.acer20246.patchlenscore.repository.mapper.RepositoryMapper;
import com.github.acer20246.patchlenscore.repository.messaging.RepoSyncProducer;
import com.github.acer20246.patchlenscore.repository.vo.RepositoryVO;
import entity.Repository;
import enums.ErrorCode;
import enums.Platform;
import enums.SyncStatus;
import exception.BizException;
import com.github.acer20246.patchlenscore.repository.messaging.SyncTrigger;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 仓库服务类，处理仓库相关的业务逻辑。
 */
@Service
@RequiredArgsConstructor
public class RepositoryService {

    private final RepositoryMapper repositoryMapper;
    private final RepoSyncProducer repoSyncProducer;

    /**
     * 创建一个新的仓库。
     *
     * @param repositoryDTO 仓库数据传输对象
     * @return 创建的仓库视图对象
     */
    public RepositoryVO createRepository(RepositoryDTO repositoryDTO) {
        // 实现创建仓库的逻辑
        URI uri;
        try {
            uri = URI.create(repositoryDTO.repositoryUrl().trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("仓库地址格式不合法: " + repositoryDTO.repositoryUrl(), e);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("仅支持 HTTPS 仓库地址");
        }
        if (uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("请勿在仓库地址中携带认证信息");
        }
        if (uri.getPort() != -1) {
            throw new IllegalArgumentException("不支持自定义端口");
        }
        // Host 白名单映射到 Platform
        Repository repository = getRepository(uri);
        String repoKey = repository.getPlatform() + "/" + repository.getOwner() + "/" + repository.getName();

        LambdaQueryWrapper<Repository> wrapper = new LambdaQueryWrapper<Repository>()
                .eq(Repository::getPlatform, repository.getPlatform())
                .eq(Repository::getOwner, repository.getOwner())
                .eq(Repository::getName, repository.getName());
        if (repositoryMapper.exists(wrapper)) {
            throw new BizException(ErrorCode.CONFLICT, "仓库已存在: " + repoKey);
        }
        // 保存仓库信息（捕获 DuplicateKeyException 兜底并发穿透）
        try {
            repositoryMapper.insert(repository);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.CONFLICT, "仓库已存在: " + repoKey, e);
        }
        // 发送仓库同步消息，触发后台同步任务
        repoSyncProducer.sendRepoSyncMessage(repository.getId(), SyncTrigger.REGISTER, false);
        return RepositoryVO.from(repository);
    }

    /**
     * 列出所有仓库。
     *
     * @return 仓库视图对象列表
     */
    public List<RepositoryVO> listRepositories() {
        return repositoryMapper.selectList(
                        new LambdaQueryWrapper<Repository>().orderByDesc(Repository::getId)
                ).stream()
                .map(RepositoryVO::from)
                .toList();
    }

    /**
     * 获取指定 ID 的仓库。
     *
     * @param id 仓库 ID
     * @return 仓库视图对象
     */
    public RepositoryVO getRepository(Long id) {
        Repository repository = repositoryMapper.selectById(id);
        if (repository == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "仓库不存在: " + id);
        }
        return RepositoryVO.from(repository);
    }

    /**
     * 根据 URI 获取仓库信息。
     *
     * @param uri 仓库 URI
     * @return 仓库对象
     */
    private static @NonNull Repository getRepository(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        Platform platform = switch (host) {
            case "github.com", "www.github.com" -> Platform.GITHUB;
            case "gitee.com", "www.gitee.com" -> Platform.GITEE;
            default -> throw new IllegalArgumentException("不支持的托管平台: " + host);
        };
        // 拆分 Path：期望 "/owner/repo(.git)"
        String path = uri.getPath();
        if (path == null) {
            throw new IllegalArgumentException("缺少仓库路径");
        }
        String trimmedPath = path.replaceAll("^/+|/+$", "");
        String[] segments = trimmedPath.split("/");
        if (segments.length != 2) {
            throw new IllegalArgumentException("仓库路径格式应为 /owner/repo(.git)");
        }

        String owner = segments[0].toLowerCase(Locale.ROOT);
        String rawName = segments[1].endsWith(".git")
                ? segments[1].substring(0, segments[1].length() - 4)
                : segments[1];
        String name = rawName.toLowerCase(Locale.ROOT);
        if (owner.isBlank() || name.isBlank()) {
            throw new IllegalArgumentException("仓库路径格式应为 /owner/repo(.git)");
        }
        Repository repository = new Repository();
        repository.setPlatform(platform);
        repository.setOwner(owner);
        repository.setName(name);
        repository.setCreatedAt(OffsetDateTime.now());
        repository.setSyncStatus(SyncStatus.INIT);
        return repository;
    }

    /**
     * 触发手动同步指定 ID 的仓库。
     *
     * @param id 仓库 ID
     * @param force 是否强制重建索引
     * @return 仓库视图对象
     */
    public RepositoryVO triggerManualSync(Long id, boolean force) {
        Repository repository = repositoryMapper.selectById(id);
        if (repository == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "仓库不存在: " + id);
        }
        repoSyncProducer.sendRepoSyncMessage(repository.getId(), SyncTrigger.MANUAL, force);
        return RepositoryVO.from(repository);
    }
}
