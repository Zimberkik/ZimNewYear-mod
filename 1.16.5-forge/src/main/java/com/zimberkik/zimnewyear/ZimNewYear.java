package com.zimberkik.zimnewyear;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.fml.RegistryObject;


@Mod(ZimNewYear.MOD_ID)
public class ZimNewYear {

    public static final String MOD_ID = "zimnewyear";

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MOD_ID);

    public static final RegistryObject<SoundEvent> POEM =
            SOUNDS.register("poem", () -> new SoundEvent(new ResourceLocation(MOD_ID, "poem")));

    public static final RegistryObject<SoundEvent> PART2 =
            SOUNDS.register("part2", () -> new SoundEvent(new ResourceLocation(MOD_ID, "part2")));

    public ZimNewYear() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        SOUNDS.register(bus);
        bus.addListener(ClientEvents::clientSetup);
        MinecraftForge.EVENT_BUS.register(ClientEvents.class);
    }
}
