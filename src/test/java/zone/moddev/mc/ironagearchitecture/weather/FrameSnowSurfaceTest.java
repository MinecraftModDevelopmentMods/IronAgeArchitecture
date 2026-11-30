package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;
import zone.moddev.mc.ironagearchitecture.roof.*;

public class FrameSnowSurfaceTest {
    private static final UUID PLAN=new UUID(5,9);
    private static final BlockPos AT=new BlockPos(3,70,4);
    private static final int[] SLOPE={0,32,0,32,8,44,12,0};
    private static final int[] TRIANGLE={0,32,32<<16,8,40,8,8,5};

    private static SnowSurface rendered(RoofCell cell,int cover,boolean samePlanAbove) {
        List<double[][]> faces=new ArrayList<>();
        if(cell.windows.isEmpty())for(RoofMeshes.Face face:RoofMeshes.get(cell,cover).faces){
            if(!face.skin || face.normal[1]<=.01)continue;
            boolean cap=true;
            for(double[] point:face.vertices)if(point[1]<1-1e-8)cap=false;
            if(!samePlanAbove||!cap)faces.add(face.vertices);
        }
        return SnowSurface.of(faces);
    }
    private static void matchesMesh(RoofCell cell,int cover) {
        for(boolean samePlanAbove:new boolean[]{false,true})
            assertArrayEquals(rendered(cell,cover,samePlanAbove).packed(),SnowSurface.frame(cell,cover,samePlanAbove).packed());
    }
    @Test public void legacyCoverThicknessAndClippedCapsMatchTheVisiblePrisms() {
        RoofCell cell=new RoofCell(PLAN,AT,TRIANGLE,SLOPE);
        for(int cover=0;cover<4;cover++)matchesMesh(cell,cover);
        assertSame(SnowSurface.EMPTY,SnowSurface.frame(cell,0,false));
        assertNotEquals(SnowSurface.frame(cell,1,false),SnowSurface.frame(cell,2,false));
        assertNotEquals(SnowSurface.frame(cell,1,false),SnowSurface.frame(cell,1,true));
    }
    @Test public void adjacentCoveringsKeepFaceOrderAndRejectUnglazedTimberAndWindowCells() {
        RoofPart timber=new RoofPart("rafter",AT,RoofPart.TIMBER,1,SLOPE);
        RoofPart thick=new RoofPart("sloped",AT,RoofPart.COVER,1,SLOPE);
        RoofPart thin=new RoofPart("triangular",AT,RoofPart.COVER,2,TRIANGLE);
        RoofPart bare=new RoofPart("bare",AT,RoofPart.COVER,0,SLOPE);
        List<RoofPart> parts=Arrays.asList(thin,bare,timber,thick);
        RoofCell mixed=new RoofCell(PLAN,AT,parts,Collections.emptyList());
        matchesMesh(mixed,0);
        assertFalse(SnowSurface.frame(mixed,0,true).empty());
        assertSame(SnowSurface.EMPTY,SnowSurface.frame(new RoofCell(PLAN,AT,Arrays.asList(timber,bare),Collections.emptyList()),3,false));
        RoofWindow window=new RoofWindow("gable",AT,0,0,0,16,16,0,0,EnumFacing.NORTH,true,false,false,false);
        RoofCell glazed=new RoofCell(PLAN,AT,parts,Collections.singletonList(window));
        assertSame(SnowSurface.EMPTY,SnowSurface.frame(glazed,2,false));
    }
}
