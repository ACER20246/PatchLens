package com.github.acer20246.patchlenscore.ast.parser;

import entity.CodeChunk;
import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class JavaAstParserImplTest {
    private final JavaAstParserImpl parser = new JavaAstParserImpl();
    private static final String SOURCE = """
            package demo;
            class Counter {
                int count;
                void run() {
                    increment();
                }
                void increment() { count++; }
            }
            """;

    @Test
    void separatesClassFieldsFromMethodBodies() {
        var chunks = parser.parse("Counter.java", SOURCE).codeChunks();

        assertThat(chunks).extracting(CodeChunk::getSymbolName)
                .containsExactly("demo.Counter", "demo.Counter#run", "demo.Counter#increment");
        assertThat(chunks.getFirst().getContent()).contains("int count;").doesNotContain("increment()");
        assertThat(chunks.get(1).getContent()).contains("increment();").doesNotContain("count++");
    }

    @Test
    void identifiesCallerCalleeAndSourceLine() {
        assertThat(parser.parse("Counter.java", SOURCE).codeSymbolRefs()).singleElement().satisfies(ref -> {
            assertThat(ref.getCallerSymbol()).isEqualTo("demo.Counter#run");
            assertThat(ref.getCalleeName()).isEqualTo("increment");
            assertThat(ref.getLineNum()).isEqualTo(5);
        });
    }

    @Test
    void splitsLongMethodWithoutLosingOrDuplicatingStatements() {
        var statements = IntStream.range(0, 160).mapToObj(i -> "step(" + i + ");").toList();
        String code = "class Job {\nvoid run() {\n" + String.join("\n", statements) + "\n}\n}";

        var parts = parser.parse("Job.java", code).codeChunks().stream()
                .filter(chunk -> chunk.getSymbolName().startsWith("Job#run#part")).toList();

        assertThat(parts).hasSizeGreaterThan(1).allSatisfy(part ->
                assertThat(part.getContent().lines().count()).isLessThanOrEqualTo(150));
        assertThat(parts.stream().flatMap(part -> part.getContent().lines())
                .filter(line -> line.startsWith("step("))).containsExactlyElementsOf(statements);
    }

    @Test
    void invalidJavaProducesNoPartialIndex() {
        var result = parser.parse("Broken.java", "class Broken { void run( {");
        assertThat(result.codeChunks()).isEmpty();
        assertThat(result.codeSymbolRefs()).isEmpty();
    }
}
