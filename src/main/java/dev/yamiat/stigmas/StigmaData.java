package dev.yamiat.stigmas;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** World-global persistent ownership and energy. Activation itself is session-local. */
public final class StigmaData extends SavedData {
    private final Map<StigmaType, Entry> entries = new EnumMap<>(StigmaType.class);
    private static final Factory<StigmaData> FACTORY = new Factory<>(StigmaData::new, StigmaData::load);

    public static StigmaData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, YamiatStigmas.ID);
    }

    private static final class Entry {
        UUID owner;
        boolean bound;
        double energy;
    }

    private Entry entry(StigmaType type) { return entries.computeIfAbsent(type, ignored -> new Entry()); }

    public UUID owner(StigmaType type) { return entry(type).owner; }

    public StigmaType ownedBy(UUID player) {
        for (StigmaType type : StigmaType.values()) {
            if (player.equals(owner(type))) return type;
        }
        return null;
    }

    public void bindInitialOwner(ServerPlayer player) {
        if (ownedBy(player.getUUID()) != null) return;
        for (StigmaType type : StigmaType.values()) {
            Entry entry = entry(type);
            if (!entry.bound && type.initialOwner.equals(player.getUUID())) {
                assign(type, player.getUUID());
                return;
            }
        }
    }

    /** Revocation is explicit: the default username cannot silently reclaim a revoked Stigma. */
    public void assign(StigmaType type, UUID player) {
        Entry entry = entry(type);
        entry.bound = true;
        entry.owner = player;
        entry.energy = player == null ? 0 : StigmaConfig.settings(type).capacity().get();
        setDirty();
    }

    public double energy(StigmaType type) { return entry(type).energy; }

    public void setEnergy(StigmaType type, double energy) {
        Entry entry = entry(type);
        double next = StigmaRules.clampEnergy(energy, StigmaConfig.settings(type).capacity().get());
        if (Double.compare(next, entry.energy) != 0) {
            entry.energy = next;
            setDirty();
        }
    }

    private static StigmaData load(CompoundTag tag, HolderLookup.Provider registries) {
        StigmaData data = new StigmaData();
        for (StigmaType type : StigmaType.values()) {
            if (!tag.contains(type.id)) continue;
            CompoundTag saved = tag.getCompound(type.id);
            Entry entry = data.entry(type);
            entry.bound = saved.getBoolean("bound");
            entry.owner = saved.hasUUID("owner") ? saved.getUUID("owner") : null;
            double energy = saved.getDouble("energy");
            entry.energy = Double.isFinite(energy) ? Math.max(0, energy) : 0;
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        for (var item : entries.entrySet()) {
            Entry entry = item.getValue();
            CompoundTag saved = new CompoundTag();
            saved.putBoolean("bound", entry.bound);
            if (entry.owner != null) saved.putUUID("owner", entry.owner);
            saved.putDouble("energy", entry.energy);
            tag.put(item.getKey().id, saved);
        }
        return tag;
    }
}
