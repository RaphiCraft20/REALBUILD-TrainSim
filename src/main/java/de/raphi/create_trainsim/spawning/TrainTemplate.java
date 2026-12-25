package de.raphi.create_trainsim.spawning;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import de.raphi.create_trainsim.controller.TrainControllerState;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.Realism.Interfaces.ITrainInterface;
import net.Realism.trains.TrainSettings;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.Text;

public record TrainTemplate(UUID id, UUID author, String name, String category, String trainClass,
        String carriages, String livery, NbtCompound data) {
    public static final int MAX_TEXT = 64;

    public TrainTemplate {
        name = checked(name);
        category = checked(category);
        trainClass = checked(trainClass);
        carriages = checked(carriages);
        livery = checked(livery);
    }

    private static String checked(String value) {
        String text = value.strip();
        if (text.isEmpty() || text.length() > MAX_TEXT || text.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid template label");
        }
        return text;
    }

    public NbtCompound write(boolean includeData) {
        NbtCompound tag = new NbtCompound();
        tag.putUuid("Id", id);
        tag.putUuid("Author", author);
        tag.putString("Name", name);
        tag.putString("Category", category);
        tag.putString("Class", trainClass);
        tag.putString("Carriages", carriages);
        tag.putString("Livery", livery);
        if (includeData) tag.put("Data", data.copy());
        return tag;
    }

    public static TrainTemplate read(NbtCompound tag) {
        return new TrainTemplate(tag.getUuid("Id"), tag.getUuid("Author"), tag.getString("Name"),
            tag.getString("Category"), tag.getString("Class"), tag.getString("Carriages"),
            tag.getString("Livery"), tag.getCompound("Data").copy());
    }

    public TrainTemplateLabels labels() {
        return new TrainTemplateLabels(name, category, trainClass, carriages, livery);
    }

    public TrainTemplate withLabels(TrainTemplateLabels labels) {
        return new TrainTemplate(id, author, labels.name(), labels.category(), labels.trainClass(),
            labels.carriages(), labels.livery(), data);
    }

    public FrontAnchoredTrain create(UUID owner) {
        DimensionPalette dimensions = DimensionPalette.read(data);
        List<Carriage> result = new ArrayList<>();
        NbtList tags = data.getList("Vehicles", NbtElement.COMPOUND_TYPE);
        if (tags.isEmpty() || tags.size() > 32) throw new IllegalArgumentException("Invalid carriage count");
        for (int i = 0; i < tags.size(); i++) {
            Carriage carriage = Carriage.read(tags.getCompound(i).copy(), null, dimensions);
            carriage.bogeys.forEach(bogey -> {
                if (bogey != null) {
                    bogey.leading().upsideDown = bogey.isUpsideDown();
                    bogey.trailing().upsideDown = bogey.isUpsideDown();
                }
            });
            result.add(carriage);
        }
        List<Integer> spacing = new ArrayList<>();
        for (int value : data.getIntArray("Spacing")) spacing.add(value);
        if (spacing.size() != result.size() - 1) throw new IllegalArgumentException("Invalid carriage spacing");
        FrontAnchoredTrain train = new FrontAnchoredTrain(owner, result, spacing, data.getBoolean("DoubleEnded"));
        train.name = Text.literal(name);
        if (data.contains("RealismSettings", NbtElement.COMPOUND_TYPE)) {
            ((ITrainInterface) (Train) train).realism$setSettings(
                TrainSettings.fromNBT(data.getCompound("RealismSettings").copy()));
        }
        TrainControllerState controller = TrainStateManager.get(train).controller();
        if (data.contains("ControllerConfiguration", NbtElement.COMPOUND_TYPE)) {
            controller.readNbt(data.getCompound("ControllerConfiguration"));
        }
        controller.apply(TrainControllerState.Command.PARKING_BRAKE_APPLY, false, false);
        return train;
    }

    public NbtCompound preview() {
        NbtCompound result = data.copy();
        NbtList vehicles = result.getList("Vehicles", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < vehicles.size(); i++) {
            NbtCompound tag = vehicles.getCompound(i);
            tag.remove("Entity");
            tag.remove("EntityPositioning");
            tag.remove("Passengers");
        }
        return result;
    }

    public NbtCompound modelPreview() {
        NbtCompound result = data.copy();
        result.remove("Materials");
        result.remove("RealismSettings");
        result.remove("ControllerConfiguration");
        NbtList vehicles = result.getList("Vehicles", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < vehicles.size(); i++) {
            NbtCompound vehicle = vehicles.getCompound(i);
            NbtCompound entity = vehicle.getCompound("Entity");
            NbtCompound modelEntity = new NbtCompound();
            if (entity.contains("Contraption", NbtElement.COMPOUND_TYPE)) {
                modelEntity.put("Contraption", entity.getCompound("Contraption").copy());
            }
            vehicle.put("Entity", modelEntity);
            vehicle.remove("EntityPositioning");
            vehicle.remove("Passengers");
        }
        return result;
    }
}
