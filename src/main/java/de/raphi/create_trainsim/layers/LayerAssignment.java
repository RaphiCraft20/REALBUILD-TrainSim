package de.raphi.create_trainsim.layers;

import java.util.Objects;
import java.util.List;
import java.util.Collections;

/**
 * Persisted key identifiers; a null train key means the action is absent from that layer.
 */
public final class LayerAssignment {
    private String normal;
    private String train;
    private List<String> trainKeys;

    public LayerAssignment(String normal, String train) {
        this.normal = Objects.requireNonNull(normal);
        this.train = train;
    }

    public String normal() {
        return normal;
    }

    public String train() {
        return train;
    }

    public List<String> trainKeys() {
        return train == null ? List.of() : trainKeys == null ? List.of(train) : Collections.unmodifiableList(trainKeys);
    }

    public boolean hasTrain() {
        return train != null;
    }

    public String active(boolean trainLayer, String unbound) {
        return trainLayer ? (train == null ? unbound : train) : normal;
    }

    public void setNormal(String normal) {
        this.normal = Objects.requireNonNull(normal);
    }

    public void addTrain() {
        if (train == null) {
            train = normal;
        }
    }

    public void setTrain(String train) {
        if (this.train == null) {
            throw new IllegalStateException("Action is not in the train layer");
        }
        this.train = Objects.requireNonNull(train);
        trainKeys = null;
    }

    public void setTrainKeys(List<String> keys) {
        if (train == null) {
            throw new IllegalStateException("Action is not in the train layer");
        }
        if (keys == null || keys.isEmpty() || keys.stream().anyMatch(Objects::isNull)
                || keys.stream().distinct().count() != keys.size()) {
            throw new IllegalArgumentException("Invalid train key combination");
        }
        train = keys.get(keys.size() - 1);
        trainKeys = keys.size() == 1 ? null : List.copyOf(keys);
    }

    public void removeTrain() {
        train = null;
        trainKeys = null;
    }
}
