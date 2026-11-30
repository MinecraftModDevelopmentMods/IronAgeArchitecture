package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class RoofFloorInsetTest {
    private static Set<String> surfaces(RoofPlan p,int rise){
        Set<String> faces=new HashSet<>();
        for(Map.Entry<Long,RoofCell> e:p.cells.entrySet()){
            BlockPos at=BlockPos.fromLong(e.getKey());
            for(RoofMeshes.Face f:RoofMeshes.drawing(e.getValue()).faces){
                List<String> points=new ArrayList<>();for(double[] v:f.vertices)points.add(String.format(java.util.Locale.ROOT,"%.7f,%.7f,%.7f",at.getX()+v[0],at.getY()+v[1]+rise,at.getZ()+v[2]));
                Collections.sort(points);faces.add(f.kind+":"+f.material+":"+points);
            }
        }
        return faces;
    }
    @Test public void insetFloorKeepsTheRoofFootprintAndLowersItsFeaturesOneBlock(){
        for(boolean axis:new boolean[]{false,true}){
            RoofPlan p=new RoofPlan();p.minX=p.minZ=0;p.maxX=p.maxZ=13;p.floorY=64;p.alongX=axis;p.gableFill[0]=p.gableFill[1]=3;
            RoofFeature window=new RoofFeature();window.id=1;window.type=RoofFeature.GABLE_WINDOW;window.u=5;window.y=65;window.height=2;window.width=1;window.gableEnd=0;p.features.add(window);
            RoofPlanner.solve(p);assertTrue(p.error,p.valid());
            RoofPlan inset=RoofFloorInset.lower(p);RoofPlanner.solve(inset);assertTrue(inset.error,inset.valid());
            assertEquals(p.id,inset.id);assertEquals(p.floorY-1,inset.floorY);assertEquals(p.width()-2,inset.width());assertEquals(p.length()-2,inset.length());
            assertEquals(1,inset.wallInset);assertEquals(1,inset.seat);assertEquals(64,inset.features.get(0).y);assertEquals(65,p.features.get(0).y);
            assertEquals("same roof and window surfaces, one block lower",surfaces(p,0),surfaces(inset,1));
        }
    }
}
