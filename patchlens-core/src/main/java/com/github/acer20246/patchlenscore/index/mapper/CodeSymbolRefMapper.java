package com.github.acer20246.patchlenscore.index.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import entity.CodeSymbolRef;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * CodeSymbolRefMapper 接口，用于批量插入 CodeSymbolRef 实体。
 * 该接口继承自 MyBatis-Plus 的 BaseMapper，提供了基本的 CRUD 操作，同时定义了一个自定义的批量插入方法 insertRows。
 */
@Mapper
public interface CodeSymbolRefMapper extends BaseMapper<CodeSymbolRef> {
    int insertRows(@Param("rows") List<CodeSymbolRef> rows);
}
