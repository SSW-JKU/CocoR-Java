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
      s.set(ch);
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
    assertEquals(0, s.elements());
    assertEquals(-1, s.first());
    assertFalse(s.get('a'));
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
    assertEquals(4, s.elements());
    assertEquals('b', s.first());
    assertTrue(s.get('c'));
    assertFalse(s.get('a'));
    assertFalse(s.get('e'));
    assertFalse(s.get('z'));
  }

  @Test
  void setOperations() {
    CharSet or = of("abc");
    or.or(of("cde"));
    assertEquals("[ae]", ranges(or));

    CharSet and = of("abc");
    and.and(of("bcd"));
    assertEquals("[bc]", ranges(and));

    CharSet diff = of("abc");
    diff.subtract(of("b"));
    assertEquals("[aa][cc]", ranges(diff));

    CharSet none = of("abc");
    none.subtract(of("abc"));
    assertNull(none.head);
  }

  @Test
  void comparisons() {
    assertTrue(of("abx").sameElements(of("xba")));
    assertFalse(of("ab").sameElements(of("abx")));
    assertFalse(of("ab").sameElements(of("ac")));

    assertTrue(of("abc").includes(of("ac")));
    assertFalse(of("abc").includes(of("cd")));

    assertTrue(of("abc").intersects(of("cd")));
    assertFalse(of("abc").intersects(of("de")));
  }

  @Test
  void cloneIsIndependent() {
    CharSet original = of("abx");
    CharSet copy = original.copy();
    assertTrue(original.sameElements(copy));

    copy.set('c');
    assertFalse(original.get('c'));
  }

  @Test
  void fillCoversAllCharacters() {
    CharSet s = new CharSet();
    s.fill();
    assertEquals(Character.MAX_VALUE + 1, s.elements());
  }
}
