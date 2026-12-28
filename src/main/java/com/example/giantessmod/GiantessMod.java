package com.example.giantessmod;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(GiantessMod.MODID)
public class GiantessMod {
    public static final String MODID = "giantessmod";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MODID);

    public static final DeferredItem<Item> GROWTH_SHARD = ITEMS.register("growth_shard",
            () -> new SizeItem(+1, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> SHRINK_SHARD = ITEMS.register("shrink_shard",
            () -> new SizeItem(-1, new Item.Properties().stacksTo(16)));

    private static Supplier<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(MODID, name)));
    }

    public static final Supplier<SoundEvent> STOMP = sound("stomp");
    public static final Supplier<SoundEvent> GROW = sound("grow");
    public static final Supplier<SoundEvent> GROW_BIG = sound("grow_big");
    public static final Supplier<SoundEvent> GROW_VOICE = sound("grow_voice");
    public static final Supplier<SoundEvent> SHRINK = sound("shrink");
    public static final Supplier<SoundEvent> WOOD_CREAK = sound("wood_creak");
    public static final Supplier<SoundEvent> WOOD_SNAP = sound("wood_snap");
    public static final Supplier<SoundEvent> CRUMBLE = sound("crumble");
    public static final Supplier<SoundEvent> GLASS_BREAK = sound("glass_break");

    // One entity type + one spawn egg per monster girl variant
    public static final Map<MonsterGirl.Variant, Supplier<EntityType<MonsterGirl>>> GIRLS =
            new EnumMap<>(MonsterGirl.Variant.class);
    public static final List<Supplier<? extends Item>> SPAWN_EGGS = new ArrayList<>();

    static {
        for (MonsterGirl.Variant v : MonsterGirl.Variant.values()) {
            GIRLS.put(v, ENTITIES.register(v.id, () ->
                    EntityType.Builder.<MonsterGirl>of((type, level) -> new MonsterGirl(type, level, v),
                                    MobCategory.MONSTER)
                            .sized(0.6f, 1.95f)
                            .clientTrackingRange(10)
                            .build(v.id)));
            SPAWN_EGGS.add(ITEMS.register(v.id + "_spawn_egg", () ->
                    new DeferredSpawnEggItem(GIRLS.get(v), v.eggPrimary, v.eggSecondary, new Item.Properties())));
        }
    }

    public GiantessMod(IEventBus bus) {
        ITEMS.register(bus);
        SOUNDS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                e.accept(GROWTH_SHARD);
                e.accept(SHRINK_SHARD);
            }
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                for (Supplier<? extends Item> egg : SPAWN_EGGS) e.accept(egg.get());
            }
        });
    }
}
