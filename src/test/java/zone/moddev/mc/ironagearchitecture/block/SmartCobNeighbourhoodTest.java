package zone.moddev.mc.ironagearchitecture.block;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class SmartCobNeighbourhoodTest {
    @Test public void editAcrossFourChunksMarksOnlyNearbyWallsAndInvalidatesRemovedMember() {
        SmartCobData data=new SmartCobData();
        BlockPos edit=new BlockPos(-16,70,0);
        Set<BlockPos> expected=new HashSet<>(Arrays.asList(edit.add(-2,-2,-2),edit.add(0,2,-1),edit.add(-1,1,0),edit.add(2,0,2)));
        for(BlockPos cell:expected)data.put(cell,SmartCobProfile.SQUARE);
        for(BlockPos outside:Arrays.asList(edit.add(3,0,0),edit.add(0,0,-3),edit.add(0,3,0)))data.put(outside,SmartCobProfile.SQUARE);
        SmartShapeDirtyData dirty=new SmartShapeDirtyData();
        Set<BlockPos> queued=new HashSet<>();
        assertTrue(SmartCobEvents.queueNearby(data,edit,Collections.singleton(edit.up()),queued,dirty));
        assertEquals(expected,queued);
        for(BlockPos at:queued)assertEquals(Integer.valueOf(1),dirty.chunk(SmartShapeDirtyData.COB,at.getX()>>4,at.getZ()>>4).get(at.toLong()));
        assertFalse(SmartCobEvents.queueNearby(data,edit,Collections.singleton(edit.up(3)),queued,dirty));
    }

    @Test public void emptyChunkStillInvalidatesWorkAndReloadUsesOriginalCityCoordinates() {
        SmartCobData data=new SmartCobData();
        BlockPos removed=new BlockPos(17,70,17);
        Set<BlockPos> queued=new HashSet<>();
        assertTrue(SmartCobEvents.queueNearby(data,removed,Collections.singleton(removed),queued,new SmartShapeDirtyData()));
        assertTrue(queued.isEmpty());
        for(int i=-75;i<=75;i++)data.put(new BlockPos(i*16,65,i*16),SmartCobProfile.SQUARE);
        SmartCobData loaded=new SmartCobData();
        loaded.readFromNBT(data.writeToNBT(new NBTTagCompound()));
        loaded.clearChunk(-1,-1);
        for(int i=-75;i<=75;i++)assertEquals(i!=-1,loaded.contains(new BlockPos(i*16,65,i*16)));
    }

    @Test public void borderEditKeepsTheSameFirstSurveySeedAndFollowupOrder() {
        BlockPos edit=new BlockPos(16,70,-16);
        SmartCobData data=new SmartCobData();
        BlockPos[] order={edit.add(-1,-1,1),edit.add(-1,0,-1),edit.add(0,-1,0),edit.add(0,1,-1)};
        for(int i=order.length-1;i>=0;i--)data.put(order[i],SmartCobProfile.SQUARE);
        Set<BlockPos> queue=new LinkedHashSet<>();
        SmartCobEvents.queueNearby(data,edit,Collections.emptySet(),queue,new SmartShapeDirtyData());
        assertEquals(Arrays.asList(order),new ArrayList<>(queue));
    }
}
