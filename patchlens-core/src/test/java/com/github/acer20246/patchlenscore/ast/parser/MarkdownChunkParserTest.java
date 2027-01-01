package com.github.acer20246.patchlenscore.ast.parser;

import entity.CodeChunk;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class MarkdownChunkParserTest {
    private final MarkdownChunkParser parser = new MarkdownChunkParser();

    @Test
    void preservesHeadingHierarchyAndSectionBoundaries() {
        String text = "# Guide\nIntro\n## Setup\nInstall\n## Usage\nRun";

        var chunks = parser.parse("doc.md", text).codeChunks();

        assertThat(chunks).extracting(CodeChunk::getSymbolName, CodeChunk::getContent).containsExactly(
                tuple("doc.md#Guide", "# Guide\nIntro"),
                tuple("doc.md#Guide/Setup", "## Setup\nInstall"),
                tuple("doc.md#Guide/Usage", "## Usage\nRun"));
    }

    @Test
    void keepsDocumentWithoutHeadingsInOneChunk() {
        String text = "First paragraph\n\nSecond paragraph";
        assertThat(parser.parse("doc.md", text).codeChunks()).singleElement().satisfies(chunk -> {
            assertThat(chunk.getSymbolName()).isEqualTo("doc.md");
            assertThat(chunk.getContent()).isEqualTo(text);
        });
    }
}
