package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** End-to-end tests, which compile generated scanners and parsers and run them. */
class GeneratedParserTest {
  private static final String LETTERS_AND_DIGITS =
      "CHARACTERS digit = \"0123456789\". letter = 'a'..'z'.\n";

  private static final String CALC =
      """
      import java.util.*;
      COMPILER Calc
        public List<Integer> results = new ArrayList<Integer>();
        public Map<String, Integer> vars = new TreeMap<String, Integer>();
        public int pragmas = 0;
      CHARACTERS
        digit  = "0123456789".
        letter = 'a'..'z'.
      TOKENS
        ident  = letter {letter | digit}.
        number = digit {digit}.
        let    = "let".
      PRAGMAS
        flag = '#' letter {letter}. (. pragmas++; .)
      COMMENTS FROM "/*" TO "*/" NESTED
      COMMENTS FROM "{" TO "}" NESTED
      IGNORE '\\n' + '\\r'
      PRODUCTIONS
      Calc = {Stat}.
      Stat (. int n; String name; .)
      = SYNC
        ( "print" Expr<out n>             (. results.add(n); .)
        | let ident                       (. name = t.val; .)
          '=' Expr<out n>                 (. vars.put(name, n); .)
        )
        WEAK ';'.
      Expr<out int n> (. int m; .)
      = Term<out n>
        { '+' Term<out m>                 (. n += m; .)
        | '-' Term<.out m.>               (. n -= m; .)
        }.
      Term<out int n> (. int m; .)
      = Factor<out n, 1> {'*' Factor<out m, 1> (. n *= m; .)}.
      Factor<out int n, int sign>         (. n = 0; .)
      = number                            (. n = sign * Integer.parseInt(t.val); .)
      | ident                             (. if (!vars.containsKey(t.val)) semErr("undefined " + t.val);
                                             else n = sign * vars.get(t.val); .)
      | '-' Factor<out n, -sign>
      | '(' Expr<out n> ')'               (. n *= sign; .).
      END Calc.
      """;

  @TempDir Path dir;

  private CocoRun generate(String grammar) throws Exception {
    CocoRun run = CocoRun.on(dir, CocoRun.FRAMES, "gen", "", grammar);
    assertEquals(0, run.errorCount(), run::messages);
    return run;
  }

  private GeneratedParser parse(String grammar, String input) throws Exception {
    return GeneratedParser.parse(generate(grammar), "gen", input);
  }

  @Test
  void calculatorEvaluatesExpressions() throws Exception {
    GeneratedParser p =
        parse(
            CALC,
            """
            let x1 = 2 + 3 * 4;   /* comment /* nested */ */
            #flag print x1;       { another { nested } one }
            print -(x1 - 4) * 2; #a #b
            """);
    assertEquals("", p.messages());
    assertEquals("[14, -20]", p.get("results").toString());
    assertEquals("{x1=14}", p.get("vars").toString());
    assertEquals(3, p.get("pragmas"));
  }

  @Test
  void calculatorReportsErrorsAndRecovers() throws Exception {
    GeneratedParser p =
        parse(
            CALC,
            """
            print 1 + ;
            print y;
            print 2 print 3;
            ) print 4;
            """);
    assertEquals(
        """
        -- line 1 col 11: invalid Factor
        -- line 2 col 7: undefined y
        -- line 3 col 9: ";" expected
        -- line 4 col 1: EOF expected
        """,
        p.messages().replace(System.lineSeparator(), "\n"));
    assertEquals(4, p.errorCount());
    assertEquals("[1, 0, 2, 3]", p.get("results").toString());
  }

  @Test
  void ignoreCaseKeepsTheOriginalTokenValue() throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\"; IGNORECASE\n"
                + "CHARACTERS letter = 'A'..'Z'.\n"
                + "TOKENS id = letter {letter}.\n"
                + "PRODUCTIONS T = \"Begin\" {id (. s += t.val + \",\"; .)} \"END\". END T.",
            "bEGIN Foo BAR end");
    assertEquals("", p.messages());
    assertEquals("Foo,BAR,", p.get("s"));
  }

  @Test
  void contextDependentTokens() throws Exception {
    // the classic example: 1..2 is a range and not two real numbers
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS int = digit {digit} | digit {digit} CONTEXT(\"..\").\n"
                + "       real = digit {digit} '.' {digit}.\n"
                + "PRODUCTIONS T = {int (. s += \"int \" + t.val + \";\"; .)\n"
                + "  | real (. s += \"real \" + t.val + \";\"; .) | \"..\" (. s += \"..;\"; .)}. END T.",
            "1..23 4.5 6");
    assertEquals("", p.messages());
    assertEquals("int 1;..;int 23;real 4.5;int 6;", p.get("s"));
  }

  @ParameterizedTest
  @CsvSource({"a = 1, assign", "a ( 1 ), call"})
  void resolversSelectAnAlternativeByLookahead(String input, String expected) throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s;\n"
                + "  boolean isAssign() { Token x = scanner.peek(); scanner.resetPeek();"
                + " return x.val.equals(\"=\"); }\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}.\n"
                + "PRODUCTIONS T = IF(isAssign()) id '=' num (. s = \"assign\"; .)\n"
                + "  | id '(' num ')' (. s = \"call\"; .). END T.",
            input);
    assertEquals("", p.messages());
    assertEquals(expected, p.get("s"));
  }

  @ParameterizedTest
  @CsvSource({"a, 1, 0", "f, 6, 0", "g, 0, 1"})
  void manyAlternativesUseSwitch(String input, int expected, int errors) throws Exception {
    CocoRun run =
        generate(
            "COMPILER T public int n;\n"
                + "PRODUCTIONS T = \"a\" (. n = 1; .) | \"b\" (. n = 2; .) | \"c\" (. n = 3; .)\n"
                + "  | \"d\" (. n = 4; .) | \"e\" (. n = 5; .) | \"f\" (. n = 6; .). END T.");
    assertTrue(run.parserSource().contains("switch (la.kind) {"));

    GeneratedParser p = GeneratedParser.parse(run, "gen", input);
    assertEquals(expected, p.get("n"));
    assertEquals(errors, p.errorCount());
  }

  @Test
  void tokenKindsCanBeUsedInSemanticActions() throws Exception {
    // a unicode escape for a line break must not end up in a comment
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}. eol = \"\\u000a\".\n"
                + "PRAGMAS option = '$' {letter}. (. s += la.kind + \" \"; .)\n"
                + "PRODUCTIONS T = {ANY (. s += t.kind + (la.kind == TokenKind.EOF ? \"\" : \" \"); .)}\n"
                + "  (\"id\" | \":=\" | \"\\u20ac\" | \"\\\"\" |). END T.",
            "a 1 $x \n b");
    assertEquals("", p.messages());
    // pragmas are processed as soon as they are the lookahead token
    assertEquals("ID OPTION NUM EOL ID", p.get("s"));
  }

  @Test
  void anyMatchesEverythingUpToTheTerminator() throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}.\n"
                + "PRODUCTIONS T = '<' {ANY (. s += t.val; .)} '>' (ANY | id) num. END T.",
            "< a 1 < b > c 2");
    assertEquals("", p.messages());
    assertEquals("a1<b", p.get("s"));
  }

  @Test
  void weakSeparatorsSkipToTheNextElement() throws Exception {
    GeneratedParser p =
        parse(
            "COMPILER T public String s = \"\";\n"
                + LETTERS_AND_DIGITS
                + "TOKENS id = letter {letter}. num = digit {digit}.\n"
                + "PRODUCTIONS T = id (. s += t.val; .) {WEAK ',' id (. s += t.val; .)} '.'. END T.",
            "a, b 1 c, d.");
    assertEquals(1, p.errorCount(), p.messages());
    assertEquals("abcd", p.get("s"));
  }

  @ParameterizedTest
  @CsvSource({"true, 1", "false, 0"})
  void checkEofOption(boolean check, int errors) throws Exception {
    GeneratedParser p =
        parse("$checkEOF=" + check + "\nCOMPILER T PRODUCTIONS T = \"a\". END T.", "a a");
    assertEquals(errors, p.errorCount());
  }
}
