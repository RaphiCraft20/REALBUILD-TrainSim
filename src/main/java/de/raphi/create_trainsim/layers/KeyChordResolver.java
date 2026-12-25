package de.raphi.create_trainsim.layers;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class KeyChordResolver<K, V> {
    private final Set<K> suppressed = new HashSet<>();

    public Set<K> update(Map<K, Set<V>> chords, Set<V> held) {
        Map<K, Set<V>> matching = new LinkedHashMap<>();
        for (var entry : chords.entrySet()) {
            if (!entry.getValue().isEmpty() && held.containsAll(entry.getValue())) {
                matching.put(entry.getKey(), entry.getValue());
            } else {
                suppressed.remove(entry.getKey());
            }
        }
        for (var entry : matching.entrySet()) {
            for (Set<V> other : matching.values()) {
                if (other.size() > entry.getValue().size() && other.containsAll(entry.getValue())) {
                    suppressed.add(entry.getKey());
                    break;
                }
            }
        }
        Set<K> result = new HashSet<>(matching.keySet());
        result.removeAll(suppressed);
        return result;
    }

    public boolean isSuppressed(K key) {
        return suppressed.contains(key);
    }

    public void clear() {
        suppressed.clear();
    }
}
