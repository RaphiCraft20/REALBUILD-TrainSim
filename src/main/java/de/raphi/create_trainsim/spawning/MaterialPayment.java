package de.raphi.create_trainsim.spawning;

import java.util.List;
import java.util.function.IntPredicate;

final class MaterialPayment {
    record Requirement(int count, boolean damage, IntPredicate matches) {
    }

    record Plan(int[] counts, int[] damage) {
    }

    private MaterialPayment() {
    }

    static Plan plan(int[] available, int[] durability, List<Requirement> requirements) {
        int[] counts = available.clone();
        int[] damage = new int[counts.length];
        for (Requirement requirement : requirements) {
            int remaining = requirement.count();
            for (int i = 0; i < counts.length && remaining > 0; i++) {
                if (counts[i] == 0 || !requirement.matches().test(i)) continue;
                if (requirement.damage()) {
                    if (durability[i] <= 0) continue;
                    int amount = Math.min(remaining, durability[i] - damage[i]);
                    damage[i] += amount;
                    remaining -= amount;
                    if (damage[i] == durability[i]) counts[i]--;
                } else {
                    int amount = Math.min(remaining, counts[i]);
                    counts[i] -= amount;
                    remaining -= amount;
                }
            }
            if (remaining > 0) return null;
        }
        return new Plan(counts, damage);
    }
}
