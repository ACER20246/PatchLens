package com.github.acer20246.patchlenscore.ast.parser;

import com.github.acer20246.patchlenscore.ast.model.AstParserResult;

/**
 * CodeAstParser 接口定义了用于解析代码为抽象语法树（AST）的通用方法。实现该接口的类可以支持不同编程语言的代码解析。
 */
public interface CodeAstParser {

    boolean isSupported(String filePath);

    AstParserResult parse(String filePath, String code);
}
