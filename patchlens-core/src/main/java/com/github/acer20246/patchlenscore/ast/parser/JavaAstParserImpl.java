package com.github.acer20246.patchlenscore.ast.parser;

import com.github.acer20246.patchlenscore.ast.model.AstParserResult;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.Position;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import entity.CodeChunk;
import entity.CodeSymbolRef;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

import static java.lang.Math.min;

/**
 * 实现了 CodeAstParser 接口的 Java 代码解析器，用于将 Java 代码解析为抽象语法树（AST）。
 */
@Slf4j
@Component
public class JavaAstParserImpl implements CodeAstParser {
    /**
     * 最大方法行数限制，用于拆分过长的方法体。
     */
    private static final int MAX_METHOD_LINES = 150;
    /**
     * 方法体拆分窗口行数限制，用于拆分过长的方法体。
     */
    private static final int FALLBACK_WINDOW_LINES = 130; // 小于 MAX_METHOD_LINES，预留安全余量


    @Override
    public boolean isSupported(String filePath) {
        return filePath!=null && filePath.toLowerCase(Locale.ROOT).endsWith(".java");
    }

    /**
     * 解析 Java 代码为抽象语法树（AST），并提取代码块和代码符号引用。
     * @param filePath Java 文件路径
     * @param code Java 代码内容
     * @return 包含代码块和代码符号引用的 AstParserResult 对象
     */
    @Override
    public AstParserResult parse(String filePath, String code) {
        if (filePath == null || code == null || code.isBlank()) {
            return AstParserResult.empty();
        }

        JavaParser parser = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));
        ParseResult<CompilationUnit> parseResult = parser.parse(code);
        if (!parseResult.isSuccessful() || parseResult.getResult().isEmpty()) {
            log.warn("Java AST 解析失败, filePath={}, problems={}", filePath, parseResult.getProblems());
            return AstParserResult.empty();
        }
        // 获取解析结果的 CompilationUnit 对象
        CompilationUnit compilationUnit = parseResult.getResult().get();
        String packageName = compilationUnit.getPackageDeclaration()
                .map(pd -> pd.getNameAsString())
                .orElse("");
        // 将代码按行拆分为列表，便于后续处理
        List<String> lines = Arrays.asList(code.split("\\R",-1));
        List<CodeChunk> codeChunks = new ArrayList<>();
        List<CodeSymbolRef> codeSymbolRefs = new ArrayList<>();
        // 遍历 CompilationUnit 中的类型声明（类、接口等），处理每个类型
        for (TypeDeclaration<?> type : compilationUnit.getTypes()) {
            handleType(type, packageName, filePath, lines, codeChunks);
        }
        // 遍历 CompilationUnit 中的所有方法调用表达式，提取代码符号引用信息
        for(MethodCallExpr methodCall : compilationUnit.findAll(MethodCallExpr.class)) {
            codeSymbolRefs.add(CodeSymbolRef.builder()
                    .filePath(filePath)
                    .callerSymbol(callerSymbol(methodCall, packageName,filePath))
                    .calleeName(methodCall.getNameAsString())
                    .lineNum(beginLine(methodCall))
                    .build());
        }
        return new AstParserResult(codeChunks, codeSymbolRefs);
    }

    /**
     * 处理类型声明（类、接口等），生成对应的 CodeChunk，并递归处理其成员。
     * @param type 类型声明对象
     * @param parentFqn 父类型的完全限定名
     * @param filePath 文件路径
     * @param lines 代码行列表
     * @param codeChunks 存储生成的 CodeChunk 的列表
     */
    private void handleType(TypeDeclaration<?> type, String parentFqn, String filePath, List<String> lines, List<CodeChunk> codeChunks) {
        if (!(type instanceof ClassOrInterfaceDeclaration cls)) {
            return;
        }
        // 构建类的完全限定名（FQN）
        String classFqn = parentFqn.isEmpty()
                ? cls.getNameAsString()
                : parentFqn + "." + cls.getNameAsString();
        // 构建类的代码块，并添加到 codeChunks 列表中
        codeChunks.add(buildClassChunk(cls, classFqn, filePath, lines));

        // 遍历类的成员，处理方法和嵌套类
        for (var member : cls.getMembers()) {
            if (member instanceof MethodDeclaration method) {
                addMethodChunks(method, classFqn, filePath, lines, codeChunks);
            } else if (member instanceof ClassOrInterfaceDeclaration nested) {
                handleType(nested, classFqn, filePath, lines, codeChunks);
            }
        }
    }
    /**
     * 构建类的代码块（CodeChunk）。
     * @param type 类型声明对象
     * @param classFqn 类的完全限定名
     * @param filePath 文件路径
     * @param lines 代码行列表
     * @return 构建的 CodeChunk 对象
     */
    private CodeChunk buildClassChunk(ClassOrInterfaceDeclaration type, String classFqn, String filePath, List<String> lines) {
        //start表示类的起始行号，考虑了Javadoc注释的情况
        int start = type.getComment()
                .map(comment -> Math.min(beginLine(type), beginLine(comment)))
                .orElse(beginLine(type));
        int end = endLine(type);
        //headerEnd表示类的头部结束行号，即类成员开始的行号
        int headerEnd = type.getMembers().stream()
                .map(Node::getBegin)
                .flatMap(Optional::stream)
                .mapToInt(position -> position.line)
                .min()
                .orElse(end)-1;
        headerEnd = Math.max(beginLine(type), Math.min(headerEnd, end));

        // 构建类的代码块内容，包括 Javadoc 注释和类定义部分
        StringBuilder content=new StringBuilder();
        type.getComment().ifPresent(c -> content.append(slice(lines, beginLine(c), endLine(c))).append('\n'));
        content.append(slice(lines, beginLine(type), headerEnd)).append('\n');

        // 处理类的字段，提取字段的代码块
        for(FieldDeclaration field : type.getFields()) {
            int fieldStart = field.getComment()
                    .map(comment -> min(beginLine(field), beginLine(comment)))
                    .orElse(beginLine(field));
            content.append(slice(lines, fieldStart, endLine(field))).append('\n');
        }
        content.append("}");
        return chunk(filePath, classFqn, start, end, content.toString());
    }
    /**
     * 将方法的代码块拆分为多个 CodeChunk，并添加到 codeChunks 列表中。
     * @param method 方法声明对象
     * @param classFqn 类的完全限定名
     * @param filePath 文件路径
     * @param lines 代码行列表
     * @param codeChunks 存储生成的 CodeChunk 的列表
     */
    private void addMethodChunks(MethodDeclaration method, String classFqn, String filePath, List<String> lines, List<CodeChunk> codeChunks) {
        // start表示方法的起始行号，考虑了Javadoc注释的情况
        int start = method.getComment()
                .map(c -> min(beginLine(method), beginLine(c)))
                .orElse(beginLine(method));
        int end = endLine(method);
        // 构建方法的代码块内容，包括 Javadoc 注释和方法定义部分
        String symbol = classFqn + "#" + method.getNameAsString();
        // 如果方法的代码块行数小于150行，或者方法体为空，则直接生成代码块
        if(end-start+1<MAX_METHOD_LINES || method.getBody().isEmpty()) {
            codeChunks.add(chunk(filePath, symbol, start, end, slice(lines, start, end)));
            return ;
        }
        // 如果方法的代码块行数大于等于150行，则将方法体拆分为多个代码块，每个代码块不超过150行
        BlockStmt body = method.getBody().get();
        if(body.getStatements().isEmpty()) {
            appendWindow(codeChunks, lines, start, end, symbol, filePath, 1);
            return ;
        }
        int headerEnd = beginLine(body);
        int headerLines = headerEnd - start + 1;
        int budget = Math.max(1, MAX_METHOD_LINES - headerLines-1);
        int part = 1;
        int groupStart = -1;
        int groupEnd = -1;
        for(var stmt : body.getStatements()) {
            int stmtStart = beginLine(stmt);
            int stmtEnd = endLine(stmt);
            // 如果当前语句的行数超过预算，则将前面的语句作为一个代码块，并开始新的代码块
            if(stmtEnd - stmtStart + 1 > budget) {
                if(groupStart!=-1) {
                    codeChunks.add(partChunkk(filePath, symbol+"#part"+part++, lines, start, headerEnd, groupStart, groupEnd));
                    groupStart = -1;
                    groupEnd = -1;
                }
                part = appendWindow(codeChunks, lines, stmtStart, stmtEnd, symbol, filePath, part);
                continue;
            }
            // 如果当前语句的行数在预算范围内，则将其加入当前代码块，如果当前代码块的总行数超过预算，则将其作为一个代码块，并开始新的代码块
            if(groupStart==-1) {
                groupStart = stmtStart;
                groupEnd = stmtEnd;
            }else if(stmtEnd-groupStart+1 < budget) {
                groupEnd = stmtEnd;
            }else{
                codeChunks.add(partChunkk(filePath, symbol+"#part"+part++, lines, start, headerEnd, groupStart, groupEnd));
                groupStart = stmtStart;
                groupEnd = stmtEnd;
            }
        }
        if(groupStart!=-1) {
            codeChunks.add(partChunkk(filePath, symbol+"#part"+part, lines, start, headerEnd, groupStart, groupEnd));
        }


    }
    /**
     * 构建方法体的代码块（CodeChunk），包括方法头部和方法体部分。
     * @param filePath 文件路径
     * @param symbol 方法的符号名称
     * @param lines 代码行列表
     * @param headerStart 方法头部的起始行号
     * @param headerEnd 方法头部的结束行号
     * @param groupStart 方法体的起始行号
     * @param groupEnd 方法体的结束行号
     * @return 构建的 CodeChunk 对象
     */
    private CodeChunk partChunkk(String filePath, String symbol, List<String> lines, int headerStart, int headerEnd, int groupStart, int groupEnd) {
        String content = slice(lines, headerStart, headerEnd) + "\n" + slice(lines, groupStart, groupEnd) + "\n}";
        // 行号记录实际方法体切片范围，避免多个子 chunk 的起止行重叠
        return chunk(filePath, symbol, groupStart, groupEnd, content);
    }

    /**
     * 将代码块拆分为多个窗口，每个窗口不超过130行，并将其添加到 codeChunks 列表中。
     * @param chunks 存储生成的 CodeChunk 的列表
     * @param lines 代码行列表
     * @param start 代码块的起始行号
     * @param end 代码块的结束行号
     * @param symbol 代码块的符号名称
     * @param filePath 文件路径
     * @param part 当前代码块的部分编号
     * @return 下一个部分编号
     */
    private int appendWindow(List<CodeChunk> chunks, List<String> lines, int start, int end, String symbol, String filePath, int part) {
        int step =FALLBACK_WINDOW_LINES ;
        int s = start;
        while(s<=end) {
            int e = Math.min(s+step-1, end);
            chunks.add(chunk(filePath, symbol+"#part"+part++, s, e, slice(lines, s, e)));
            if(e==end) {
                break;
            }
            s = e+1;
        }
        return part;
    }

    /**
     * 获取调用者的符号名称。
     * @param callExpr 方法调用表达式
     * @param packageName 包名
     * @param filePath 文件路径
     * @return 调用者的符号名称
     */
    private String callerSymbol(MethodCallExpr callExpr, String packageName, String filePath) {
        Optional<MethodDeclaration> method = callExpr.findAncestor(MethodDeclaration.class);
        if(method.isPresent()) {
            MethodDeclaration methodDecl = method.get();
            String owner = enclosingClassFqn(methodDecl, packageName);
            return owner.isEmpty()? filePath: owner + "#" + methodDecl.getNameAsString();
        }
        Optional<ConstructorDeclaration> constructor = callExpr.findAncestor(ConstructorDeclaration.class);
        if(constructor.isPresent()) {
            ConstructorDeclaration constructorDecl = constructor.get();
            String owner = enclosingClassFqn(constructorDecl, packageName);
            return owner.isEmpty()? filePath: owner + "#" + "#init";

        }
        String owner = enclosingClassFqn(callExpr, packageName);
        return owner.isEmpty()? filePath: owner;
    }

    /**
     * 获取节点所在的类的完全限定名。
     * @param node 节点
     * @param packageName 包名
     * @return 类的完全限定名
     */
    private String enclosingClassFqn(Node node, String packageName) {
        Deque<String> names = new ArrayDeque<>();
        Node current = node;
        while (current != null) {
            if (current instanceof ClassOrInterfaceDeclaration cls) {
                names.addFirst(cls.getNameAsString());
            }
            current = current.getParentNode().orElse(null);
        }
        if (names.isEmpty()) {
            return packageName;
        }
        String classes = String.join(".", names);
        return packageName.isEmpty() ? classes : packageName + "." + classes;
    }
    /**
     * 创建一个代码块。
     * @param filePath 文件路径
     * @param symbol 符号名称
     * @param start 开始行号
     * @param end 结束行号
     * @param content 内容
     * @return 代码块
     */
    private static CodeChunk chunk(String filePath, String symbol, int start, int end, String content) {
        return CodeChunk.builder()
                .filePath(filePath)
                .symbolName(symbol)
                .startLine(start)
                .endLine(end)
                .content(content)
                .build();
    }

    private static int beginLine(Node node) {
        return node.getBegin().map(position -> position.line).orElse(1);
    }

    private static int endLine(Node node) {
        return node.getEnd().map(position -> position.line).orElse(beginLine(node));
    }
    private static List<String> toLines(String code) {
        return Arrays.asList(code.split("\\R",-1));
    }

    /**
     * 从代码行列表中提取指定范围的代码片段。
     * @param lines 代码行列表
     * @param startLine 起始行号（从1开始）
     * @param endLine 结束行号（从1开始）
     * @return 提取的代码片段
     */
    private static String slice(List<String> lines, int startLine, int endLine) {
        startLine = Math.max(1, startLine);
        endLine = Math.min(lines.size(), endLine);
        if (startLine > endLine) {
            return "";
        }
        return String.join("\n", lines.subList(startLine - 1, endLine));
    }
}
