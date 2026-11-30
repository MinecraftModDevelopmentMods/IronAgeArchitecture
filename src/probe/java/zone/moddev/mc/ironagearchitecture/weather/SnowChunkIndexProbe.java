package zone.moddev.mc.ironagearchitecture.weather;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.world.WorldServer;

/** Check canonical keys with real section values and exercise changes in a separate index. */
public final class SnowChunkIndexProbe {
    private SnowChunkIndexProbe() {}

    public static void check(WorldServer world) {
        world.getChunkFromChunkCoords(0,0);
        world.getChunkFromChunkCoords(-2,1);
        check(new SnowRuntime.State().chunks,SnowRuntime.state(world).chunks);
    }

    private static <S> void check(Map<Long,S> index,Map<Long,S> loaded) {
        long zero=SnowRuntime.chunkKey(0,0);
        long negative=SnowRuntime.chunkKey(-2,1);
        long diagonal=SnowRuntime.chunkKey(1,1);
        S origin=loaded.get(zero),other=loaded.get(negative);
        require(origin!=null && other!=null && origin!=other,"loaded records at canonical keys");
        require(zero==0 && negative==0xfffffffe00000001L && diagonal==0x100000001L,"packed coordinates");
        index.put(zero,origin);
        index.put(negative,other);
        index.computeIfAbsent(diagonal,k->origin);
        require(index.put(zero,other)==origin && index.get(zero)==other,"replace coordinate zero");
        require(index.computeIfAbsent(negative,k->origin)==other,"preserve a loaded record");
        require(new ArrayList<>(index.keySet()).equals(Arrays.asList(zero,negative,diagonal)),"insertion order");
        require(index.remove(zero)==other && !index.containsKey(zero),"remove key zero");
        index.put(zero,origin);
        require(new ArrayList<>(index.keySet()).equals(Arrays.asList(negative,diagonal,zero)),"reinsert after removal");
        index.clear();
        require(index.isEmpty(),"clear the index");
    }

    private static void require(boolean condition,String check) {
        if(!condition)throw new IllegalStateException("Roof snow chunk index: "+check);
    }
}
