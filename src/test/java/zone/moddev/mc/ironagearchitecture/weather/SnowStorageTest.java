package zone.moddev.mc.ironagearchitecture.weather;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;
import zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.Node;

public class SnowStorageTest {
    private static final int[] TRIANGLE={3,0,1,0,0,1,32,32,1,0};
    private static final BlockPos FIRST=new BlockPos(-32,0,16),LAST=new BlockPos(-17,255,31);

    @Test public void sharesPaletteAndRestoresEveryFieldAcrossTheChunk(){
        Node first=new Node(FIRST),dry=new Node(FIRST.up()),last=new Node(LAST);
        first.level=9;first.mask=7;first.edges=15;first.drop=24;first.age=2400000;
        last.level=1;last.mask=2;last.edges=3;last.drop=1;last.age=37;
        first.surface=new SnowSurface(TRIANGLE);last.surface=new SnowSurface(TRIANGLE);
        NBTTagCompound tag=SnowStorage.write(false,Arrays.asList(first,dry,last));
        assertEquals(2,tag.getInteger("version"));assertFalse(tag.getBoolean("indexed"));
        assertEquals(TRIANGLE.length+2,tag.getByteArray("shapes").length);
        assertEquals(6,tag.getIntArray("records").length);
        Map<Long,Node> restored=new LinkedHashMap<>();
        SnowStorage.read(tag,-2,1,restored);
        assertEquals(3,restored.size());
        for(Node original:Arrays.asList(first,dry,last)){
            Node node=restored.get(original.pos.toLong());
            assertEquals(original.pos,node.pos);assertEquals(original.level,node.level);
            assertEquals(original.mask,node.mask);assertEquals(original.edges,node.edges);
            assertEquals(original.drop,node.drop);assertEquals(original.age,node.age);
            assertEquals(original.surface,node.surface);assertEquals(original.level>0,node.repair);
        }
        assertSame(restored.get(FIRST.toLong()).surface,restored.get(LAST.toLong()).surface);
        assertEquals(tag,SnowStorage.write(false,restored.values()));
    }

    @Test public void onlySnowCoveredCellsCarryProgressAcrossASave(){
        Node dry=new Node(FIRST),wet=new Node(LAST);
        wet.level=1;wet.surface=new SnowSurface(TRIANGLE);
        NBTTagCompound first=SnowStorage.write(true,Arrays.asList(dry,wet));
        dry.age=1199;
        assertEquals(first,SnowStorage.write(true,Arrays.asList(dry,wet)));
        wet.age=1199;
        NBTTagCompound next=SnowStorage.write(true,Arrays.asList(dry,wet));
        assertNotEquals(first,next);
        Map<Long,Node> restored=new LinkedHashMap<>();
        SnowStorage.read(next,-2,1,restored);
        assertEquals(0,restored.get(FIRST.toLong()).age);
        assertEquals(1199,restored.get(LAST.toLong()).age);
    }

    @Test public void oldSparseSnowMigratesWithDryCellsAndMissingIndexEntries(){
        NBTTagCompound previous=new NBTTagCompound();previous.setInteger("version",1);previous.setIntArray("index",new int[]{0});
        NBTTagCompound wet=new NBTTagCompound();wet.setLong("pos",LAST.toLong());wet.setByte("level",(byte)5);
        wet.setByte("mask",(byte)4);wet.setByte("edges",(byte)3);wet.setByte("drop",(byte)8);
        wet.setInteger("age",291);wet.setIntArray("surface",TRIANGLE.clone());
        NBTTagList owners=new NBTTagList();owners.appendTag(wet);previous.setTag("snow",owners);
        Map<Long,Node> legacy=new LinkedHashMap<>(),restored=new LinkedHashMap<>();
        SnowStorage.read(previous,-2,1,legacy);
        SnowStorage.read(SnowStorage.write(true,legacy.values()),-2,1,restored);
        assertEquals(0,restored.get(FIRST.toLong()).level);
        Node node=restored.get(LAST.toLong());assertEquals(5,node.level);assertEquals(4,node.mask);
        assertEquals(3,node.edges);assertEquals(8,node.drop);assertEquals(291,node.age);
        assertArrayEquals(TRIANGLE,node.surface.packed());
    }

    @Test public void timerOnlySaveReusesLayoutWithoutChangingTheQueuedSnapshot(){
        Node first=new Node(FIRST),dry=new Node(FIRST.up()),last=new Node(LAST);
        first.level=2;first.age=43;first.surface=new SnowSurface(TRIANGLE);
        last.level=5;last.age=63;last.surface=new SnowSurface(TRIANGLE);
        NBTTagCompound before=SnowStorage.write(false,Arrays.asList(first,dry,last));
        int[] oldRecords=before.getIntArray("records").clone();
        first.age=92;dry.age=100;last.age=12;
        NBTTagCompound after=SnowStorage.updateAges(before,true,Arrays.asList(first,dry,last));
        assertSame(before.getIntArray("index"),after.getIntArray("index"));
        assertSame(before.getByteArray("shapes"),after.getByteArray("shapes"));
        assertArrayEquals(oldRecords,before.getIntArray("records"));
        assertEquals(SnowStorage.write(true,Arrays.asList(first,dry,last)),after);
    }

    @Test(expected=IllegalArgumentException.class) public void invalidPaletteReferenceIsRejected(){
        Node n=new Node(FIRST);n.level=3;n.mask=2;n.surface=new SnowSurface(TRIANGLE);
        NBTTagCompound tag=SnowStorage.write(true,Arrays.asList(n));
        tag.setIntArray("records",new int[]{3<<16,0,1});
        SnowStorage.read(tag,-2,1,new LinkedHashMap<Long,Node>());
    }
}
