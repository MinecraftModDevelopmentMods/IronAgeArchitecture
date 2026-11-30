package zone.moddev.mc.ironagearchitecture.weather;

import java.util.Iterator;
import java.util.Map;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class SnowWatchQueueTest {
    @Test public void partialPacketsKeepTheirPlaceWhileCompletedChunksAreRemoved() {
        Map<Long,SnowNetwork.Pending> chunks=SnowNetwork.pendingChunks(null);
        try {
            for(int i=0;i<32;i++)chunks.put(SnowRuntime.chunkKey(i,i),new SnowNetwork.Pending());
            long negative=SnowRuntime.chunkKey(-2,1);
            chunks.put(negative,new SnowNetwork.Pending());
            SnowNetwork.Pending partial=chunks.get(0L);
            partial.add(new BlockPos(0,20,0));
            partial.add(new BlockPos(0,50,0));
            Iterator<Map.Entry<Long,SnowNetwork.Pending>> cursor=chunks.entrySet().iterator();
            assertSame(partial,cursor.next().getValue());
            partial.remove(partial.next());
            assertEquals(1,partial.count);
            assertEquals(SnowRuntime.chunkKey(1,1),cursor.next().getKey().longValue());
            cursor.remove();
            assertEquals(SnowRuntime.chunkKey(2,2),cursor.next().getKey().longValue());
            assertNull(chunks.get(SnowRuntime.chunkKey(1,1)));
            assertSame(partial,chunks.computeIfAbsent(0L,key -> new SnowNetwork.Pending()));
            assertEquals(0L,chunks.keySet().iterator().next().longValue());
            SnowNetwork.unwatch(null,-2,1);
            assertFalse(chunks.containsKey(negative));
        } finally {
            SnowNetwork.logout(null);
        }
    }
}
