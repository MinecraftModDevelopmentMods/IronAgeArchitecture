package zone.moddev.mc.ironagearchitecture.weather;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class SnowNetworkTest {
    @Test public void overlappingChangesCoalesceThroughHeightAndChunkBoundaries() {
        SnowNetwork.Pending pending = new SnowNetwork.Pending();
        for (int y : new int[]{255,16,0,127,15}) {
            pending.add(new BlockPos(-17,y,-32));
            pending.add(new BlockPos(-17,y,-32));
        }
        pending.add(new BlockPos(-32,0,-17));
        int[] expected = {15,240,15*256+15,16*256+15,127*256+15,255*256+15};
        for (int i=0;i<expected.length;i++) {
            assertEquals(expected.length-i,pending.count);
            assertEquals(expected[i],pending.next());
            pending.remove(expected[i]);
        }
        assertEquals(0,pending.count);
        pending.add(new BlockPos(-17,255,-32));
        assertEquals(255*256+15,pending.next());
    }

    @Test public void packetFreezesCurrentValuesAndSendsRemovedCellsAsClears() {
        BlockPos at = new BlockPos(-17,255,-32);
        SnowRuntime.Node node = new SnowRuntime.Node(at);
        int[] face = {3,0,0,0,32,0,0,0,0,32};
        node.surface = new SnowSurface(face);
        node.level=9; node.mask=7; node.edges=15; node.drop=24; node.meltUntil=123456L;
        SnowNetwork.Snapshot packet = new SnowNetwork.Snapshot(3,-2,-2,true,3);
        assertTrue(packet.append(at.toLong(),node));
        assertTrue(packet.append(at.west().toLong(),node));
        assertTrue(packet.append(at.down().toLong(),null));
        assertFalse(packet.append(at.down(2).toLong(),null));
        node.level=1; node.mask=2; node.meltUntil=1L; node.surface=SnowSurface.EMPTY;

        ByteBuf buffer = Unpooled.buffer();
        try {
            packet.toBytes(buffer);
            // The original wire format uses two dictionary entries and 21 bytes per position.
            assertEquals(15 + 4 + face.length + 3*21,buffer.readableBytes());
            assertEquals(2,buffer.getUnsignedByte(13));
            SnowNetwork.Snapshot decoded = new SnowNetwork.Snapshot();
            decoded.fromBytes(buffer);
            assertEquals(0,buffer.readableBytes());
            assertEquals(3,decoded.dimension);
            assertTrue(decoded.first);
            assertEquals(3,decoded.nodes.size());
            SnowRuntime.Node first = decoded.nodes.get(0);
            assertEquals(at,first.pos);
            assertEquals(9,first.level);
            assertEquals(7,first.mask);
            assertEquals(15,first.edges);
            assertEquals(24,first.drop);
            assertEquals(123456L,first.meltUntil);
            assertArrayEquals(face,first.surface.packed());
            assertSame(first.surface,decoded.nodes.get(1).surface);
            assertEquals(at.down(),decoded.nodes.get(2).pos);
            assertEquals(0,decoded.nodes.get(2).level);
            assertTrue(decoded.nodes.get(2).surface.empty());
        } finally {
            buffer.release();
        }
    }

    @Test public void packetStopsBeforeTheByteLimitEvenWithRoomForMoreCells() {
        SnowNetwork.Snapshot packet=new SnowNetwork.Snapshot(0,0,0,true,32);
        // Four distinguishable dictionaries, each with 4,090 packed coordinates and counts.
        int[] packed = new int[4090];
        for (int i=0;i<packed.length;i+=10) packed[i]=3;
        SnowRuntime.Node node = new SnowRuntime.Node(BlockPos.ORIGIN);
        node.level=1; node.mask=2;
        for (int i=0;i<4;i++) {
            Arrays.fill(packed,1,10,i);
            node.surface=new SnowSurface(packed);
            assertEquals(i<3,packet.append(i,node));
        }
    }
}
