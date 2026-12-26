package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Tests the notations for attributes, and syntax errors in grammars. */
class GrammarSyntaxTest {
  @TempDir Path dir;

  @ParameterizedTest(name = "{0} used as {1}")
  @CsvSource(
      delimiter = ';',
      value = {
        "<int i>;             <1>;                  void A(int i) {;           A(1)",
        "<.int i.>;           <.a>b.>;              void A(int i) {;           A(a>b)",
        "<out int r>;         <out x>;              int A() {;                 x = A()",
        "<^int r>;            <^x>;                 int A() {;                 x = A()",
        "<.out int r.>;       <.out x.>;            int A() {;                 x = A()",
        "<.^int r, int i.>;   <.^x[f(1, 2)], 3.>;   int A(int i) {;           x[f(1, 2)] = A(3)",
        "<out int r, int i>;  <out x[i, (j)], 3>;   int A(int i) {;           x[i, (j)] = A(3)",
        "<out int[] r>;       <out x>;              int[] A() {;               x = A()",
        "<out java.util.Map<K, L<V>> r>; <out x>;   java.util.Map<K, L<V>> A() {; x = A()"
      })
  void attributes(String declaration, String use, String method, String call) throws IOException {
    CocoRun run =
        CocoRun.on(
            dir, "COMPILER T PRODUCTIONS T = A" + use + ". A" + declaration + " = \"a\". END T.");
    assertEquals("", run.messages());
    String parser = run.parserSource().replaceAll(" +", " ");
    assertTrue(parser.contains("\t" + method), parser);
    assertTrue(parser.contains("\t" + call + ";"), parser);
  }

  @ParameterizedTest(name = "{1}: {0}")
  @CsvSource(
      delimiter = ';',
      quoteCharacter = '`',
      value = {
        "T PRODUCTIONS T = \"t\". END T.;                     \"COMPILER\" expected",
        "COMPILER = PRODUCTIONS T = \"t\". END T.;            ident expected",
        "COMPILER T TOKENS a b = . PRODUCTIONS T = a. END T.; invalid TokenFactor",
        "COMPILER T TOKENS a + PRODUCTIONS T = a. END T.;     this symbol not expected in TokenDecl",
        "COMPILER T COMMENTS \"a\" PRODUCTIONS T = \"t\". END T.; \"FROM\" expected",
        "COMPILER T IGNORE 'a' + PRODUCTIONS T = \"t\". END T.; invalid SimSet",
        "COMPILER T CHARACTERS a = 'a' .. b. PRODUCTIONS T = \"t\". END T.; char expected",
        "COMPILER T IGNORE 'a' 'b' PRODUCTIONS T = \"t\". END T.; this symbol not expected in Coco",
        "COMPILER T PRODUCTIONS T \"t\". END T.;              \"=\" expected",
        "COMPILER T PRODUCTIONS T = (\"t\". END T.;           \")\" expected",
        "COMPILER T PRODUCTIONS T = [\"t\". END T.;           \"]\" expected",
        "COMPILER T PRODUCTIONS T = {\"t\". END T.;           \"}\" expected",
        "COMPILER T PRODUCTIONS T = WEAK (\"t\"). END T.;     invalid Sym",
        "COMPILER T PRODUCTIONS T = \"t\" (. a()  ;            \".)\" expected",
        "COMPILER T PRODUCTIONS T = \"t\". END T;             \".\" expected"
      })
  void syntaxErrors(String grammar, String expected) throws IOException {
    CocoRun run = CocoRun.on(dir, grammar);
    assertTrue(run.messages().contains(": " + expected), run::messages);
    assertTrue(run.errorCount() > 0);
  }

  @Test
  void importsPrecedeTheParserClass() throws IOException {
    CocoRun run =
        CocoRun.on(
            dir,
            "import java.util.List;\nimport java.util.Map;\n"
                + "COMPILER T PRODUCTIONS T = \"t\". END T.");
    assertEquals(0, run.errorCount(), run::messages);
    String parser = run.parserSource();
    assertTrue(parser.indexOf("import java.util.Map;") > 0, parser);
    assertTrue(parser.indexOf("import java.util.Map;") < parser.indexOf("public class Parser"));
  }
}
