package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class YamlTest {
    @Test
    void readsWhatTheWorkflowsUse() {
        String text = """
                # A comment
                name: A text with # no comment, and one # here
                on:
                  push:
                    branches: [main, "1.x"]
                  pull_request:
                permissions: {} # nothing
                cache: [] # nothing either

                jobs:
                  a:
                    if: ${{ always() }}
                    steps:
                      - name: "First: # one"
                        run: |
                          # A comment of the script
                          if true; then
                            echo 'a: b'

                          fi
                      # Between two steps
                      - uses: a/b@c # v1
                  b:
                    needs:
                      - a
                """;

        assertEquals(
                Map.of(
                        "name", "A text with",
                        "on", Map.of("push", Map.of("branches", List.of("main", "1.x")), "pull_request", ""),
                        "permissions", Map.of(),
                        "cache", List.of(),
                        "jobs",
                                Map.of(
                                        "a",
                                        Map.of(
                                                "if",
                                                "${{ always() }}",
                                                "steps",
                                                List.of(
                                                        Map.of(
                                                                "name",
                                                                "First: # one",
                                                                "run",
                                                                "# A comment of the script\nif true; then\n"
                                                                        + "  echo 'a: b'\n\nfi\n"),
                                                        Map.of("uses", "a/b@c"))),
                                        "b",
                                        Map.of("needs", List.of("a")))),
                Yaml.parse(text));
    }

    /** Each of these texts is right in YAML, or a program could read it in another way than this class. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "a: &anchor b",
                "a: *anchor",
                "<<: b",
                "a: !!str b",
                "a: >\n  b",
                "a: |+\n  b",
                "a: b\n  c",
                "a: b\na: c",
                "a: b: c",
                "a: 'b",
                "a: \"\\u0062\"",
                "a: {b: c}",
                "a: [b, [c]]",
                "a: [b,\n  c]",
                "a:\n  - b\n c: d",
                "a:\n- b",
                "a:\n  -\n    b: c",
                "\"a\": b",
                "? a",
                "a:\n\tb: c",
                "---\na: b",
                "a: b\n...\nc: d",
                "a: |\n    b\n  c",
                "a: b # c\u2028d: e",
                "a: b # c\rd: e",
                "[a]"
            })
    void refusesEverythingElse(String text) {
        assertThrows(IllegalArgumentException.class, () -> Yaml.parse(text));
    }
}
