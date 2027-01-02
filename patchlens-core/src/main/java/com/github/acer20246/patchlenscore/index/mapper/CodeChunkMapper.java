package com.github.acer20246.patchlenscore.index.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import entity.CodeChunk;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * CodeChunkMapper 接口，用于批量插入 CodeChunk 实体。
 * 该接口继承自 MyBatis-Plus 的 BaseMapper，提供了基本的 CRUD 操作，同时定义了一个自定义的批量插入方法 insertRows。
 */
@Mapper
public interface CodeChunkMapper extends BaseMapper<CodeChunk> {


    int insertRows(@Param("rows") List<CodeChunk> rows);

    List<CodeChunk> selectExistingEmbeddings(@Param("repoId") Long repoId,
                                            @Param("model") String model,
                                            @Param("hashes") List<String> hashes);
}
