package de.raphi.create_trainsim.client.notification;

import net.minecraft.text.Text;

public record TrainNotification(Text title, Text value, Type type) {
    public enum Type { INFO, WARNING, ERROR }
}
