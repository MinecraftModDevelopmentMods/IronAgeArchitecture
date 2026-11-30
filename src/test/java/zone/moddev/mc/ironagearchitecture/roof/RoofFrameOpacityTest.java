package zone.moddev.mc.ironagearchitecture.roof;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class RoofFrameOpacityTest {
    private static final BlockPos POS=new BlockPos(5,70,13);
    private static final UUID PLAN=new UUID(11,13);

    private static RoofCell frame(RoofPart... parts) {
        return new RoofCell(PLAN,POS,Arrays.asList(parts),Collections.emptyList());
    }

    private static RoofPart panel(int kind,int material,int... data) {
        return new RoofPart("part",POS,kind,material,data);
    }

    @Test public void clippedCoversShadeOnlyTheCellContainingTheirCentre() {
        int[] quad={0,0,0,32,0,0,0,0};
        for (int sum=-1;sum<=65;sum++) {
            quad[4]=sum-16;
            quad[5]=16;
            assertEquals(sum>=0 && sum<64,frame(panel(RoofPart.COVER,1,quad)).coveredInCell);
        }
        int[] triangle={0,0,0,32,32,0,0,4};
        for (int sum=-1;sum<=97;sum++) {
            triangle[5]=sum-64;
            assertEquals(sum>=0 && sum<96,frame(panel(RoofPart.COVER,2,triangle)).coveredInCell);
        }
    }

    @Test public void uncoveredFramesAndGlazingPassLightAndReplacedCoversReclassify() {
        int[] fragments={0,0,0,32,32,32,0,4, 0,0,0,32,0,32,0,0};
        RoofPart cover=panel(RoofPart.COVER,0,fragments);
        for (int kind : new int[]{RoofPart.TIMBER,RoofPart.WALL,RoofPart.FASCIA,RoofPart.SOFFIT,RoofPart.WINDOW,RoofPart.GUTTER}) {
            assertFalse(frame(panel(kind,1,fragments),cover).coveredInCell);
        }
        RoofCell glazed=frame(panel(RoofPart.WINDOW,1,fragments));
        RoofCell covered=frame(cover.withMaterial(3));
        assertFalse(RoofCell.read(glazed.write()).coveredInCell);
        assertTrue(RoofCell.read(covered.write()).coveredInCell);
    }
}
