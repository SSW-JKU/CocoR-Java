package Coco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CharSetTest {

  private static CharSet of(String chars) {
    CharSet s = new CharSet();
    for (char ch : chars.toCharArray()) {
      s.Set(ch);
    }
    return s;
  }

  /** Renders the ranges, to check that they are sorted and maximally merged. */
  private static String ranges(CharSet s) {
    StringBuilder b = new StringBuilder();
    for (CharSet.Range r = s.head; r != null; r = r.next) {
      b.append('[').append((char) r.from).append((char) r.to).append(']');
    }
    return b.toString();
  }

  @Test
  void emptySet() {
    CharSet s = new CharSet();
    assertEquals(0, s.Elements());
    assertEquals(-1, s.First());
    assertFalse(s.Get('a'));
  }

  @Test
  void keepsRangesSortedAndMerged() {
    assertEquals("[aa][cc][ee]", ranges(of("eca")));
    assertEquals("[ab]", ranges(of("ab")), "extend upwards");
    assertEquals("[ab]", ranges(of("ba")), "extend downwards");
    assertEquals("[ac]", ranges(of("acb")), "close a gap");
    assertEquals("[ac]", ranges(of("abcb")), "already contained");
  }

  @Test
  void membership() {
    CharSet s = of("bcdx");
    assertEquals(4, s.Elements());
    assertEquals('b', s.First());
    assertTrue(s.Get('c'));
    assertFalse(s.Get('a'));
    assertFalse(s.Get('e'));
    assertFalse(s.Get('z'));
  }

  @Test
  void setOperations() {
    CharSet or = of("abc");
    or.Or(of("cde"));
    assertEquals("[ae]", ranges(or));

    CharSet and = of("abc");
    and.And(of("bcd"));
    assertEquals("[bc]", ranges(and));

    CharSet diff = of("abc");
    diff.Subtract(of("b"));
    assertEquals("[aa][cc]", ranges(diff));

    CharSet none = of("abc");
    none.Subtract(of("abc"));
    assertNull(none.head);
  }

  @Test
  void comparisons() {
    assertTrue(of("abx").Equals(of("xba")));
    assertFalse(of("ab").Equals(of("abx")));
    assertFalse(of("ab").Equals(of("ac")));

    assertTrue(of("abc").Includes(of("ac")));
    assertFalse(of("abc").Includes(of("cd")));

    assertTrue(of("abc").Intersects(of("cd")));
    assertFalse(of("abc").Intersects(of("de")));
  }

  @Test
  void cloneIsIndependent() {
    CharSet original = of("abx");
    CharSet copy = original.Clone();
    assertTrue(original.Equals(copy));

    copy.Set('c');
    assertFalse(original.Get('c'));
  }

  @Test
  void fillCoversAllCharacters() {
    CharSet s = new CharSet();
    s.Fill();
    assertEquals(Character.MAX_VALUE + 1, s.Elements());
  }
}
