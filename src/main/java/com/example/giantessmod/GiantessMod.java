package com.example.giantessmod;

import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(GiantessMod.MODID)
public class GiantessMod {
    public static final String MODID = "giantessmod";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, MODID);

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
    public static final Supplier<SoundEvent> SHRINK = sound("shrink");
    public static final Supplier<SoundEvent> WOOD_CREAK = sound("wood_creak");
    public static final Supplier<SoundEvent> WOOD_SNAP = sound("wood_snap");
    public static final Supplier<SoundEvent> CRUMBLE = sound("crumble");
    public static final Supplier<SoundEvent> GLASS_BREAK = sound("glass_break");

    public GiantessMod(IEventBus bus) {
        ITEMS.register(bus);
        SOUNDS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                e.accept(GROWTH_SHARD);
                e.accept(SHRINK_SHARD);
            }
        });
    }
}
