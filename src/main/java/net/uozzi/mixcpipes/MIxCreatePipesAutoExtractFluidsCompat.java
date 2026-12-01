package net.uozzi.mixcpipes;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;

@Mod(MIxCreatePipesAutoExtractFluidsCompat.MODID)
public class MIxCreatePipesAutoExtractFluidsCompat {
    public static final String MODID = "mixcreatepipesautoextract";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MIxCreatePipesAutoExtractFluidsCompat(IEventBus modEventBus, ModContainer modContainer) {
    }
}
