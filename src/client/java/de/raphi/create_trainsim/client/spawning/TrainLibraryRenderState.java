package de.raphi.create_trainsim.client.spawning;

public final class TrainLibraryRenderState {
    private static boolean rendering;

    private TrainLibraryRenderState() {
    }

    public static boolean isRendering() {
        return rendering;
    }

    static void setRendering(boolean value) {
        rendering = value;
    }
}
