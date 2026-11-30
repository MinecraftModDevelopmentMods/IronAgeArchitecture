package zone.moddev.mc.ironagearchitecture.roof;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import org.junit.Test;
import static org.junit.Assert.*;

public class RoofSnapshotWriterTest {
    @Test public void chunkSavesReuseBytesUntilARoofActuallyChanges() {
        BlockPos p=new BlockPos(-12,72,2);
        RoofCell original=new RoofCell(new UUID(8,9),p,new int[]{0,32,0,32,8,8,4,0},new int[0]);
        NBTTagCompound old=new NBTTagCompound(),descriptor=original.write();
        descriptor.setLong("pos",p.toLong());
        NBTTagList list=new NBTTagList();
        list.appendTag(descriptor);
        old.setTag(RoofChunkStorage.LEGACY,list);
        RoofChunkStorage loaded=RoofChunkStorage.load(old,-1,0);
        assertEquals(original,loaded.view.get(p.toLong()));
        assertTrue(loaded.needsSnapshot());
        assertTrue(loaded.prepareSnapshot());
        assertFalse(loaded.needsSnapshot());
        assertFalse(loaded.save(old));
        assertFalse(old.hasKey(RoofChunkStorage.LEGACY));
        byte[] first=old.getByteArray(RoofChunkStorage.PACKED);
        NBTTagCompound next=new NBTTagCompound();
        loaded.save(next);
        assertSame(first,next.getByteArray(RoofChunkStorage.PACKED));
        RoofChunkStorage cold=RoofChunkStorage.load(next,-1,0);
        assertFalse(cold.save(next));
        assertSame(first,next.getByteArray(RoofChunkStorage.PACKED));
        RoofCell replacement=new RoofCell(new UUID(11,21),p,Collections.emptyList(),Collections.emptyList());
        cold.put(p.toLong(),replacement);
        assertTrue(cold.save(next));
        assertNotSame(first,next.getByteArray(RoofChunkStorage.PACKED));
        assertEquals(replacement,RoofChunkStorage.load(next,-1,0).view.get(p.toLong()));
        assertEquals(original,RoofChunkStorage.load(old,-1,0).view.get(p.toLong()));
        cold.put(p.toLong(),null);
        cold.save(next);
        assertNull(RoofChunkStorage.load(next,-1,0));
    }

    @Test public void malformedOrMisplacedPackedCellsFailClosed() {
        NBTTagCompound tag=new NBTTagCompound();
        for(byte[] invalid:Arrays.asList(new byte[]{42,0,0,0,0},new byte[]{2,0,0,0,0,1},
                new byte[]{2,0,0,0,1,127,-1,-1,-1},new byte[]{2,0,2,0,0})) {
            tag.setByteArray(RoofChunkStorage.PACKED,invalid);
            try { RoofChunkStorage.load(tag,0,0); fail("Expected invalid roof bytes to be rejected"); }
            catch(IllegalStateException expected) { }
        }
        RoofChunkStorage store=new RoofChunkStorage();
        BlockPos p=new BlockPos(25,66,0);
        store.put(p.toLong(),new RoofCell(new UUID(2,4),p,new int[0],new int[0]));
        store.save(tag);
        try { RoofChunkStorage.load(tag,0,0); fail("Expected cross-chunk record to be rejected"); }
        catch(IllegalStateException expected) { }
    }
    @Test public void vanillaNbtReaderReceivesTheExistingCellFormat() {
        UUID plan=new UUID(21,43);
        BlockPos p=new BlockPos(-4,72,3);
        int[] data={0,32,0,32,8,8,4,0};
        RoofPart part=new RoofPart("rafter \0\u00e9",p,RoofPart.TIMBER,2,data,EnumFacing.WEST);
        RoofWindow window=new RoofWindow("window \u4e2d\ud83d\ude00",p,-1,2,3,4,5,6,7,EnumFacing.EAST,false,true,true,true).rise(9);
        Map<Long,RoofCell> cells=new LinkedHashMap<>();
        cells.put(p.toLong(),new RoofCell(plan,p,data,data));
        cells.put(p.up().toLong(),new RoofCell(plan,p,Collections.singletonList(part),Collections.singletonList(window)));
        cells.put(p.down().toLong(),new RoofCell(plan,p,Collections.emptyList(),Collections.emptyList()));
        cells.put(p.east().toLong(),null);
        RoofChunkStorage store=new RoofChunkStorage();
        Map<Long,RoofCell> stored=new HashMap<>();
        for(Map.Entry<Long,RoofCell> entry:cells.entrySet()) if(entry.getValue()!=null) {
            store.put(entry.getKey(),entry.getValue());
            stored.put(entry.getKey(),entry.getValue());
        }
        NBTTagCompound disk=new NBTTagCompound();
        store.save(disk);
        assertEquals(3,disk.getByteArray(RoofChunkStorage.PACKED)[0]);
        assertEquals(stored,RoofChunkStorage.load(disk,-1,0).view);
        NBTTagCompound expected=new NBTTagCompound();
        NBTTagList entries=new NBTTagList();
        for (Map.Entry<Long,RoofCell> entry:cells.entrySet()) {
            RoofCell cell=entry.getValue();
            NBTTagCompound tag=cell==null?new NBTTagCompound():cell.write();
            if(cell==null) tag.setBoolean("delete",true);
            tag.setLong("pos",entry.getKey());
            entries.appendTag(tag);
        }
        expected.setTag("cells",entries);
        ByteBuf buffer=Unpooled.buffer(16);
        try {
            buffer.writeZero(13).skipBytes(13); // existing packet header
            RoofSnapshotWriter.write(buffer,cells);
            assertEquals(buffer.readableBytes(),RoofSnapshotWriter.encodedSize(cells));
            assertEquals(buffer.writerIndex(),buffer.capacity());
            assertEquals(expected,ByteBufUtils.readTag(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test public void broadPhaseIncludesPreciselyTheTranslatedIntersections() {
        List<AxisAlignedBB> boxes=Arrays.asList(new AxisAlignedBB(0,0,0,.5,.75,1),
                new AxisAlignedBB(.5,.5,0,1,1,.5));
        for(BlockPos pos:Arrays.asList(BlockPos.ORIGIN,new BlockPos(24,88,-35),new BlockPos(-29999999,70,29999999))) {
            for(AxisAlignedBB query:Arrays.asList(new AxisAlignedBB(.5,0,0,1,1,1),new AxisAlignedBB(.25,.4,.4,.75,.9,.75),
                    new AxisAlignedBB(1,0,0,2,1,1),new AxisAlignedBB(-1,-1,-1,0,0,0))) {
                AxisAlignedBB world=query.offset(pos);
                List<AxisAlignedBB> expected=new ArrayList<>(),actual=new ArrayList<>();
                for(AxisAlignedBB local:boxes) {
                    AxisAlignedBB offset=local.offset(pos);
                    if(offset.intersectsWith(world)) expected.add(offset);
                }
                RoofMeshes.addCollisionBoxes(boxes,pos,world,actual);
                assertEquals(expected,actual);
            }
        }
    }
}
