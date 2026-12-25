package de.raphi.create_trainsim.spawning;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class TrainLibrarySelection {
    public static final Comparator<String> LABEL_ORDER =
        String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    public record ClassKey(String category, String name) {
        public String label() {
            return category + " / " + name;
        }

        public boolean matches(TrainTemplate template) {
            return category.equals(template.category()) && name.equals(template.trainClass());
        }
    }

    private TrainLibrarySelection() {
    }

    public static List<ClassKey> classes(List<TrainTemplate> templates) {
        return templates.stream().map(t -> new ClassKey(t.category(), t.trainClass())).distinct()
            .sorted(Comparator.comparing(ClassKey::label, LABEL_ORDER)).toList();
    }

    public static List<String> carriages(List<TrainTemplate> templates, ClassKey key) {
        return templates.stream().filter(key::matches).map(TrainTemplate::carriages)
            .distinct().sorted(LABEL_ORDER).toList();
    }

    public static List<String> liveries(List<TrainTemplate> templates, ClassKey key, String carriages) {
        return templates.stream().filter(key::matches).filter(t -> t.carriages().equals(carriages))
            .map(TrainTemplate::livery).distinct().sorted(LABEL_ORDER).toList();
    }

    public static String preferredLivery(List<String> liveries) {
        return liveries.stream().filter(TrainLibrarySelection::isDefaultLivery).min(LABEL_ORDER)
            .orElseGet(() -> liveries.stream().min(LABEL_ORDER).orElse(null));
    }

    private static boolean isDefaultLivery(String name) {
        // Existing presets store the translated default text rather than a language-independent ID.
        return name.equalsIgnoreCase("Default") || name.equalsIgnoreCase("Standard");
    }

    public static TrainTemplate select(List<TrainTemplate> templates, ClassKey key, String carriages, String livery) {
        return templates.stream().filter(key::matches)
            .filter(t -> Objects.equals(t.carriages(), carriages) && Objects.equals(t.livery(), livery))
            .min(Comparator.comparing(TrainTemplate::name, LABEL_ORDER).thenComparing(TrainTemplate::id))
            .orElse(null);
    }

    public static TrainTemplate representative(List<TrainTemplate> templates, ClassKey key) {
        List<String> setups = carriages(templates, key);
        if (setups.isEmpty()) return null;
        String setup = setups.get(0);
        return select(templates, key, setup, preferredLivery(liveries(templates, key, setup)));
    }
}
