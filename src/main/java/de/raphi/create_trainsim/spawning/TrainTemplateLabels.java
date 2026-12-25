package de.raphi.create_trainsim.spawning;

import net.minecraft.network.PacketByteBuf;

public record TrainTemplateLabels(String name, String category, String trainClass, String carriages, String livery) {
    public boolean matchesIgnoringCase(TrainTemplateLabels other) {
        return name.equalsIgnoreCase(other.name) && category.equalsIgnoreCase(other.category)
            && trainClass.equalsIgnoreCase(other.trainClass) && carriages.equalsIgnoreCase(other.carriages)
            && livery.equalsIgnoreCase(other.livery);
    }

    public void write(PacketByteBuf packet) {
        packet.writeString(name, TrainTemplate.MAX_TEXT);
        packet.writeString(category, TrainTemplate.MAX_TEXT);
        packet.writeString(trainClass, TrainTemplate.MAX_TEXT);
        packet.writeString(carriages, TrainTemplate.MAX_TEXT);
        packet.writeString(livery, TrainTemplate.MAX_TEXT);
    }

    public static TrainTemplateLabels read(PacketByteBuf packet) {
        return new TrainTemplateLabels(packet.readString(TrainTemplate.MAX_TEXT), packet.readString(TrainTemplate.MAX_TEXT),
            packet.readString(TrainTemplate.MAX_TEXT), packet.readString(TrainTemplate.MAX_TEXT),
            packet.readString(TrainTemplate.MAX_TEXT));
    }
}
