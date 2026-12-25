package de.raphi.create_trainsim.layers;

import java.util.Map;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class KeyChordResolverTest {
    @Test
    public void longerMatchingChordSuppressesSubsetUntilSubsetIsReleased() {
        var resolver = new KeyChordResolver<String, String>();
        var chords = Map.of("forward", Set.of("w"), "full", Set.of("ctrl", "w"),
            "other", Set.of("x", "y"));
        assertEquals(Set.of("full"), resolver.update(chords, Set.of("ctrl", "w")));
        assertEquals(Set.of(), resolver.update(chords, Set.of("w")));
        assertEquals(Set.of(), resolver.update(chords, Set.of()));
        assertEquals(Set.of("forward"), resolver.update(chords, Set.of("w")));
        assertEquals(Set.of("forward", "other"), resolver.update(chords, Set.of("w", "x", "y")));
    }

    @Test
    public void arbitraryOrderAndOverlappingChordsAreSupported() {
        var resolver = new KeyChordResolver<String, String>();
        var chords = Map.of("a", Set.of("a"), "ab", Set.of("a", "b"),
            "abc", Set.of("a", "b", "c"));
        assertEquals(Set.of(), resolver.update(chords, Set.of("b")));
        assertEquals(Set.of("ab"), resolver.update(chords, Set.of("a", "b")));
        assertEquals(Set.of("abc"), resolver.update(chords, Set.of("a", "b", "c")));
        assertEquals(Set.of(), resolver.update(chords, Set.of("a", "b")));
        resolver.clear();
        assertEquals(Set.of("ab"), resolver.update(chords, Set.of("a", "b")));
    }
}
