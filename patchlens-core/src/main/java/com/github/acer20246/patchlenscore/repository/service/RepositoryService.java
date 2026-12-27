package com.github.acer20246.patchlenscore.repository.service;

import com.github.acer20246.patchlenscore.repository.dto.RepositoryDTO;
import com.github.acer20246.patchlenscore.repository.mapper.RepositoryMapper;
import com.github.acer20246.patchlenscore.repository.messaging.RepoSyncProducer;
import com.github.acer20246.patchlenscore.repository.vo.RepositoryVO;
import entity.Repository;
import enums.Platform;
import enums.SyncStatus;
import com.github.acer20246.patchlenscore.repository.messaging.SyncTrigger;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RepositoryService {

    private final RepositoryMapper repositoryMapper;
    private final RepoSyncProducer repoSyncProducer;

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
        // 保存仓库信息
        repositoryMapper.insert(repository);
        repoSyncProducer.sendRepoSyncMessage(repository.getId(), SyncTrigger.REGISTER);
        return new RepositoryVO(repository.getId(), repository.getPlatform(), repository.getOwner(), repository.getName(), repository.getSyncStatus(), repository.getCreatedAt()
        );
    }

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

        String owner = segments[0];
        String name = segments[1].endsWith(".git")
                ? segments[1].substring(0, segments[1].length() - 4)
                : segments[1];
        Repository repository = new Repository();
        repository.setPlatform(platform);
        repository.setOwner(owner);
        repository.setName(name);
        repository.setCreatedAt(OffsetDateTime.now());
        repository.setSyncStatus(SyncStatus.INIT);
        return repository;
    }
}
