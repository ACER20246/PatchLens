package com.github.acer20246.patchlenscore.ast.parser;

import com.github.acer20246.patchlenscore.ast.model.AstParserResult;
import entity.CodeChunk;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.Node;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;
import org.commonmark.parser.IncludeSourceSpans;
import org.commonmark.parser.Parser;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

@Component
public class MarkdownChunkParser implements CodeAstParser {

    private static final int MAX_HEADING_LEVEL = 3;

    private final Parser parser = Parser.builder()
            .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
            .build();

    @Override
    public boolean isSupported(String filePath) {
        if (filePath == null) {
            return false;
        }
        String lower = filePath.toLowerCase(Locale.ROOT);
        return lower.endsWith(".md") || lower.endsWith(".markdown");
    }

    @Override
    public AstParserResult parse(String filePath, String code) {
        if (filePath == null || code == null || code.isBlank()) {
            return AstParserResult.empty();
        }

        Node document = parser.parse(code);
        List<String> lines = Arrays.asList(code.split("\\R", -1));
        List<HeadingInfo> headings = new ArrayList<>();

        document.accept(new AbstractVisitor() {
            @Override
            public void visit(Heading heading) {
                if (heading.getLevel() <= MAX_HEADING_LEVEL
                        && !heading.getSourceSpans().isEmpty()) {
                    headings.add(new HeadingInfo(
                            heading.getLevel(),
                            headingText(heading),
                            heading.getSourceSpans().get(0).getLineIndex() + 1));
                }
            }
        });

        List<CodeChunk> chunks = new ArrayList<>();

        if (headings.isEmpty()) {
            String content = slice(lines, 1, lines.size());
            if (!content.isBlank()) {
                chunks.add(chunk(filePath, filePath, 1, lines.size(), content));
            }
            return new AstParserResult(chunks, List.of());
        }

        int firstLine = headings.get(0).line();
        if (firstLine > 1) {
            String preamble = slice(lines, 1, firstLine - 1);
            if (!preamble.isBlank()) {
                chunks.add(chunk(filePath, filePath + "#preamble", 1, firstLine - 1, preamble));
            }
        }

        Deque<HeadingInfo> stack = new ArrayDeque<>();

        for (int i = 0; i < headings.size(); i++) {
            HeadingInfo heading = headings.get(i);

            while (!stack.isEmpty() && stack.peek().level() >= heading.level()) {
                stack.pop();
            }
            stack.push(heading);

            List<String> path = new ArrayList<>();
            for (Iterator<HeadingInfo> it = stack.descendingIterator(); it.hasNext(); ) {
                String title = it.next().title();
                path.add(title.isEmpty() ? "section" : title);
            }

            int start = heading.line();
            int end = (i + 1 < headings.size())
                    ? headings.get(i + 1).line() - 1
                    : lines.size();

            if (start > end) {
                continue;
            }

            String symbol = filePath + "#" + String.join("/", path);
            if (symbol.length() > 256) {
                symbol = symbol.substring(0, 256);
            }

            chunks.add(chunk(filePath, symbol, start, end,
                    slice(lines, start, end)));
        }

        return new AstParserResult(chunks, List.of());
    }

    private static String headingText(Heading heading) {
        StringBuilder sb = new StringBuilder();
        appendText(heading, sb);
        return sb.toString().trim();
    }

    private static void appendText(Node node, StringBuilder sb) {
        for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
            if (child instanceof Text text) {
                sb.append(text.getLiteral());
            } else if (child instanceof Code code) {
                sb.append(code.getLiteral());
            } else if (child instanceof SoftLineBreak || child instanceof HardLineBreak) {
                sb.append(' ');
            } else {
                appendText(child, sb);
            }
        }
    }

    private static CodeChunk chunk(String filePath,
                                   String symbol,
                                   int startLine,
                                   int endLine,
                                   String content) {
        return CodeChunk.builder()
                .filePath(filePath)
                .symbolName(symbol)
                .startLine(startLine)
                .endLine(endLine)
                .content(content)
                .build();
    }


    private static String slice(List<String> lines, int startLine, int endLine) {
        startLine = Math.max(1, startLine);
        endLine = Math.min(lines.size(), endLine);
        if (startLine > endLine) {
            return "";
        }
        return String.join("\n", lines.subList(startLine - 1, endLine));
    }

    private record HeadingInfo(int level, String title, int line) {
    }
}