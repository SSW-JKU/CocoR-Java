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
        tab.unescape("a\\\\\\'\\\"\\r\\n\\t\\v\\0\\b\\f\\a\\x0041\\u20aCz"));
  }

  @Test
  void escape() {
    assertEquals("a\\\\\\'\\\"\\t\\r\\n\\u0001\\u20ac", tab.escape("a\\'\"\t\r\n\u0001\u20ac"));
  }

  @Test
  void escapeAndUnescapeAreInverse() {
    String s = "\u0000 \\ ' \" \t \u007f \u0080 \uffff";
    assertEquals(s, tab.unescape(tab.escape(s)));
  }

  @Test
  void findsSymbolsByName() {
    Symbol terminal = tab.newSym(Node.t, "a", 1);
    Symbol nonterminal = tab.newSym(Node.nt, "B", 2);
    assertSame(terminal, tab.findSym("a"));
    assertSame(nonterminal, tab.findSym("B"));
    assertSame(tab.eofSy, tab.findSym("EOF"));
    assertNull(tab.findSym("c"));
  }

  @Test
  void findsCharacterClasses() {
    CharSet set = new CharSet();
    set.set('x');
    CharClass named = tab.newCharClass("x", set);
    assertSame(named, tab.findCharClass("x"));
    assertSame(named, tab.findCharClass(set.copy()));
    assertNull(tab.findCharClass("y"));
    assertNull(tab.findCharClass(new CharSet()));
    assertEquals("#A", tab.newCharClass("#", new CharSet()).name);
    assertEquals("#B", tab.newCharClass("#", new CharSet()).name);
  }

  @Test
  void traceSwitches() {
    tab.setDDT("$afgijpsx5?");
    boolean[] expected = {true, true, true, true, true, true, true, true, true, false};
    for (int i = 0; i < expected.length; i++) {
      assertEquals(expected[i], tab.ddt[i], "switch " + i);
    }
  }

  @Test
  void packageOptionDoesNotOverrideCommandLine() {
    tab.setOption("$package=a.b");
    assertEquals("a.b", tab.nsName);
    tab.setOption("$package=c");
    assertEquals("a.b", tab.nsName);
  }

  @Test
  void checkEofOption() {
    assertTrue(tab.checkEOF);
    tab.setOption("$checkEOF=false");
    assertFalse(tab.checkEOF);
    tab.setOption("$checkEOF=true");
    assertTrue(tab.checkEOF);
    tab.setOption("$unknown=false");
    assertTrue(tab.checkEOF);
  }

  @Test
  void setOperations() {
    BitSet a = new BitSet(10);
    a.set(1, 4);
    BitSet b = new BitSet(10);
    b.set(2);
    assertEquals(3, Sets.elements(a));
    assertTrue(Sets.intersect(a, b));
    Sets.subtract(a, b);
    assertFalse(Sets.intersect(a, b));
    assertEquals("{1, 3}", a.toString());
    assertTrue(Sets.equals(a, (BitSet) a.clone()));
    assertFalse(Sets.equals(a, b));
  }
}
