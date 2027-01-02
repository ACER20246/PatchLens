package com.github.acer20246.patchlenscore.ast.model;

import entity.CodeChunk;
import entity.CodeSymbolRef;

import java.util.List;

/**
 * AST 解析结果，包含代码块和代码符号引用列表。
 * @param codeChunks
 * @param codeSymbolRefs
 */
public record AstParserResult(

        List<CodeChunk> codeChunks,
        List<CodeSymbolRef> codeSymbolRefs
) {
    public AstParserResult(List<CodeChunk> codeChunks, List<CodeSymbolRef> codeSymbolRefs) {
        this.codeChunks = codeChunks;
        this.codeSymbolRefs = codeSymbolRefs;
    }
    public static AstParserResult empty() {
        return new AstParserResult(List.of(), List.of());
    }
}
