package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.util.BitSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TabTest {
  private Tab tab;

  @BeforeEach
  void createTab() {
    Parser parser = new Parser(new Scanner(new ByteArrayInputStream(new byte[0])));
    tab = new Tab(parser);
  }

  @Test
  void unescape() {
    assertEquals(
        "a\\'\"\r\n\t\u000b\0\b\f\u0007A\u20acz",
        tab.Unescape("a\\\\\\'\\\"\\r\\n\\t\\v\\0\\b\\f\\a\\x0041\\u20aCz"));
  }

  @Test
  void escape() {
    assertEquals("a\\\\\\'\\\"\\t\\r\\n\\u0001\\u20ac", tab.Escape("a\\'\"\t\r\n\u0001\u20ac"));
  }

  @Test
  void escapeAndUnescapeAreInverse() {
    String s = "\u0000 \\ ' \" \t \u007f \u0080 \uffff";
    assertEquals(s, tab.Unescape(tab.Escape(s)));
  }

  @Test
  void findsSymbolsByName() {
    Symbol terminal = tab.NewSym(Node.t, "a", 1);
    Symbol nonterminal = tab.NewSym(Node.nt, "B", 2);
    assertSame(terminal, tab.FindSym("a"));
    assertSame(nonterminal, tab.FindSym("B"));
    assertSame(tab.eofSy, tab.FindSym("EOF"));
    assertNull(tab.FindSym("c"));
  }

  @Test
  void findsCharacterClasses() {
    CharSet set = new CharSet();
    set.Set('x');
    CharClass named = tab.NewCharClass("x", set);
    assertSame(named, tab.FindCharClass("x"));
    assertSame(named, tab.FindCharClass(set.Clone()));
    assertNull(tab.FindCharClass("y"));
    assertNull(tab.FindCharClass(new CharSet()));
    assertEquals("#A", tab.NewCharClass("#", new CharSet()).name);
    assertEquals("#B", tab.NewCharClass("#", new CharSet()).name);
  }

  @Test
  void traceSwitches() {
    tab.SetDDT("$afgijpsx5?");
    boolean[] expected = {true, true, true, true, true, true, true, true, true, false};
    for (int i = 0; i < expected.length; i++) {
      assertEquals(expected[i], tab.ddt[i], "switch " + i);
    }
  }

  @Test
  void packageOptionDoesNotOverrideCommandLine() {
    tab.SetOption("$package=a.b");
    assertEquals("a.b", tab.nsName);
    tab.SetOption("$package=c");
    assertEquals("a.b", tab.nsName);
  }

  @Test
  void checkEofOption() {
    assertTrue(tab.checkEOF);
    tab.SetOption("$checkEOF=false");
    assertFalse(tab.checkEOF);
    tab.SetOption("$checkEOF=true");
    assertTrue(tab.checkEOF);
    tab.SetOption("$unknown=false");
    assertTrue(tab.checkEOF);
  }

  @Test
  void setOperations() {
    BitSet a = new BitSet(10);
    a.set(1, 4);
    BitSet b = new BitSet(10);
    b.set(2);
    assertEquals(3, Sets.Elements(a));
    assertTrue(Sets.Intersect(a, b));
    Sets.Subtract(a, b);
    assertFalse(Sets.Intersect(a, b));
    assertEquals("{1, 3}", a.toString());
    assertTrue(Sets.Equals(a, (BitSet) a.clone()));
    assertFalse(Sets.Equals(a, b));
  }
}
