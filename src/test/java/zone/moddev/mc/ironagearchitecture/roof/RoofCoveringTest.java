package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class RoofCoveringTest {
    @Test public void sharedFragmentsCostOneSectionAndTimberIsIgnored() {
        UUID id=new UUID(7,9); BlockPos a=new BlockPos(15,80,0),b=a.east();
        RoofPart cover=new RoofPart("sheet",a,RoofPart.COVER,0,new int[0]);
        RoofPart beam=new RoofPart("beam",a,RoofPart.TIMBER,0,new int[0]);
        Map<Long,RoofCell> cells=new TreeMap<>();
        cells.put(a.toLong(),new RoofCell(id,a,Arrays.asList(cover,beam),Collections.emptyList()));
        cells.put(b.toLong(),new RoofCell(id,a,Collections.singletonList(cover),Collections.emptyList()));
        Map<String,List<Long>> units=RoofCovering.index(cells);
        assertEquals(1,units.size()); assertEquals(2,units.get("sheet").size());
    }

    @Test public void legacyVerticalSlicesShareTheirPaidOwner() {
        UUID id=new UUID(7,9); BlockPos a=new BlockPos(3,80,0);
        Map<Long,RoofCell> cells=new TreeMap<>();
        for(int y=0;y<3;y++) cells.put(a.up(y).toLong(),new RoofCell(id,a,new int[0],new int[8]));
        assertEquals(1,RoofCovering.index(cells).size());
    }

    @Test public void coveringProgressAndSelectionSurviveJobSerialization() {
        RoofDesignConstruction.Job job=new RoofDesignConstruction.Job();
        job.covering=3; job.coverUnits.addAll(Arrays.asList("first","second"));
        RoofDesignConstruction.Job restored=RoofDesignConstruction.Job.read(job.write());
        assertEquals(3,restored.covering); assertEquals(job.coverUnits,restored.coverUnits);
        assertEquals(0,restored.escrow.units());
        assertEquals(0,RoofDesignConstruction.Job.read(new NBTTagCompound()).covering);
    }

    @Test(expected=IllegalArgumentException.class) public void invalidCoveringMaterialIsRejected() {
        NBTTagCompound n=new NBTTagCompound();n.setInteger("covering",4);RoofDesignConstruction.Job.read(n);
    }
}
