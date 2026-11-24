package zone.moddev.mc.ironagearchitecture.probe;

import java.util.*;
import java.nio.file.*;
import net.minecraft.init.Biomes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import zone.moddev.mc.ironagearchitecture.roof.*;
import zone.moddev.mc.ironagearchitecture.weather.*;

/** Untimed preparation of a snowy copy of the existing 500-house typed-roof fixture. */
public final class RoofSnowCityProbe {
    final WorldServer world;final MinecraftServer server;int chunk,coated;boolean done;
    RoofSnowCityProbe(WorldServer w,MinecraftServer s){world=w;server=s;}
    public static void start(WorldServer w,MinecraftServer s){net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(new RoofSnowCityProbe(w,s));}
    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e){if(done||e.phase!=TickEvent.Phase.END)return;try{if(chunk<26*25){int x=1+chunk%26,z=1+chunk/26;chunk++;net.minecraft.world.chunk.Chunk c=world.getChunkFromChunkCoords(x,z);Arrays.fill(c.getBiomeArray(),(byte)Biome.getIdForBiome(Biomes.ICE_PLAINS));c.setChunkModified();for(long key:RoofData.get(world).chunk(world,x,z).keySet()){BlockPos p=BlockPos.fromLong(key);if(SnowRuntime.setLevel(world,p,9))coated++;}if(chunk%100==0)System.out.println("IAA_SNOW_CITY_CHUNKS "+chunk+" coated="+coated);return;}
        if(coated<10000)throw new IllegalStateException("Snow city fixture incomplete: "+coated);world.getWorldInfo().setRaining(true);world.getWorldInfo().setRainTime(200000);server.saveAllWorlds(false);Map<String,Object> result=new LinkedHashMap<>();result.put("passed",true);result.put("houses",500);result.put("coatedCells",coated);result.put("preparationOnly",true);result.put("runtimeSha256",System.getProperty("iaa.runtimeSha256"));Files.write(Paths.get(System.getProperty("iaa.receipt")),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(result).getBytes(java.nio.charset.StandardCharsets.UTF_8));done=true;server.initiateShutdown();
    }catch(Exception error){done=true;error.printStackTrace();server.initiateShutdown();}}
}
