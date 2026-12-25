package de.raphi.create_trainsim.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class NotificationQueue<T> {
    public record Frame<T>(T value, double slot, double visibility) {}

    private final List<Entry<T>> entries = new ArrayList<>();

    public void add(String key, T value, long now, long duration, long animation, int limit, boolean merge) {
        if (duration < 0 || animation <= 0 || limit < 1) throw new IllegalArgumentException("Invalid notification timing or limit");
        Objects.requireNonNull(key);
        Objects.requireNonNull(value);
        update(now, animation, limit);
        if (merge) {
            for (Entry<T> entry : entries) {
                if (entry.key.equals(key)) {
                    double visible = entry.visibility(now);
                    entry.value = value;
                    entry.fromVisibility = visible;
                    entry.enterAt = visible > 0 ? now : Math.max(now, entry.enterAt);
                    entry.animation = animation;
                    entry.expiresAt = entry.enterAt + animation + duration;
                    return;
                }
            }
        }

        double[] positions = positions(now);
        while (entries.size() >= limit) entries.remove(entries.size() - 1);
        for (int i = 0; i < entries.size(); i++) entries.get(i).move(positions[i], i + 1, now, animation);
        long enterAt = entries.isEmpty() ? now : now + animation;
        entries.add(0, new Entry<>(key, value, enterAt, duration, animation, now));
    }

    public List<Frame<T>> frames(long now, long animation, int limit) {
        update(now, animation, limit);
        double[] positions = positions(now);
        List<Frame<T>> result = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            Entry<T> entry = entries.get(i);
            double visible = entry.visibility(now);
            if (positions[i] >= -0.000001 && visible > 0) {
                result.add(new Frame<>(entry.value, Math.max(0, positions[i]), visible));
            }
        }
        return result;
    }

    public void clear() {
        entries.clear();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    private void update(long now, long animation, int limit) {
        if (animation <= 0 || limit < 1) throw new IllegalArgumentException("Invalid notification animation or limit");
        double[] positions = positions(now);
        boolean changed = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry<T> entry = entries.get(i);
            if (now >= entry.expiresAt + entry.animation || i >= limit) {
                entries.remove(i);
                changed = true;
            } else {
                entry.startSlot = positions[i];
            }
        }
        if (changed) {
            for (int i = 0; i < entries.size(); i++) {
                Entry<T> entry = entries.get(i);
                entry.move(entry.startSlot, i, now, animation);
            }
        }
    }

    private double[] positions(long now) {
        double[] positions = new double[entries.size()];
        for (int i = 0; i < entries.size(); i++) positions[i] = entries.get(i).position(now);
        for (int i = positions.length - 2; i >= 0; i--) {
            positions[i] = Math.min(positions[i], positions[i + 1] - 1);
        }
        return positions;
    }

    private static double ease(double progress) {
        double x = Math.max(0, Math.min(1, progress));
        return x * x * (3 - 2 * x);
    }

    private static final class Entry<T> {
        final String key;
        T value;
        long enterAt;
        long expiresAt;
        long animation;
        double fromVisibility;
        double originSlot;
        double startSlot;
        int targetSlot;
        long moveAt;
        long moveDuration;

        Entry(String key, T value, long enterAt, long duration, long animation, long now) {
            this.key = key;
            this.value = value;
            this.enterAt = enterAt;
            this.expiresAt = enterAt + animation + duration;
            this.animation = animation;
            move(0, 0, now, animation);
        }

        void move(double start, int target, long now, long duration) {
            originSlot = start;
            startSlot = start;
            targetSlot = target;
            moveAt = now;
            moveDuration = duration;
        }

        double position(long now) {
            return originSlot + (targetSlot - originSlot) * ease((double) (now - moveAt) / moveDuration);
        }

        double visibility(long now) {
            if (now < enterAt) return 0;
            if (now < enterAt + animation) {
                return fromVisibility + (1 - fromVisibility) * ease((double) (now - enterAt) / animation);
            }
            if (now < expiresAt) return 1;
            return 1 - ease((double) (now - expiresAt) / animation);
        }
    }
}
