package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.util.math.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RoofTimberJointTest {
    @Test public void savedInfillLosesOnlyTheFaceHiddenByTimber() {
        for(boolean axis:new boolean[]{false,true})for(int rise:new int[]{0,16}){
            BlockPos at=new BlockPos(0,70,0);
            int depths=(-16&65535)|(-16<<16);
            RoofPart wall=new RoofPart("wall",at,RoofPart.WALL,3,new int[]{0,32,0,32,24,24+rise,depths,2|(axis?1:0)});
            RoofPart beam=new RoofPart("beam",at,RoofPart.TIMBER,1,new int[]{0,32,12,20,8,8+rise,8,axis?1:0});
            RoofCell saved=new RoofCell(new UUID(2,9),at,Arrays.asList(wall,beam),Collections.emptyList());
            RoofCell loaded=RoofCell.read(saved.write());
            assertEquals("saved geometry and paid parts are unchanged",saved,loaded);
            RoofMeshes.Mesh mesh=RoofMeshes.get(loaded,0);
            double visible=0;
            for(RoofMeshes.Face face:mesh.faces)if(face.kind==RoofPart.WALL&&face.normal[1]<-.1){
                for(int i=1;i<face.vertices.length-1;i++){
                    double[] a=face.vertices[0],b=face.vertices[i],c=face.vertices[i+1];
                    visible+=Math.abs((b[0]-a[0])*(c[2]-a[2])-(b[2]-a[2])*(c[0]-a[0]))*.5;
                }
            }
            assertEquals("plaster remains outside the timber's footprint", .75,visible,1e-8);
            RayTraceResult timber=mesh.trace(at,new Vec3d(.5,70,.5),new Vec3d(.5,72,.5));
            assertNotNull(timber);assertEquals(RoofPart.TIMBER,loaded.parts.get((Integer)timber.hitInfo).kind);
            double x=axis?.125:.5,z=axis?.5:.125;
            RayTraceResult infill=mesh.trace(at,new Vec3d(x,70,z),new Vec3d(x,72,z));
            assertNotNull(infill);assertEquals(RoofPart.WALL,loaded.parts.get((Integer)infill.hitInfo).kind);
            assertEquals("collision stays conservative",RoofMeshes.get(new RoofCell(loaded.plan,at,Collections.singletonList(wall),Collections.emptyList()),0).boxes.size()+RoofMeshes.get(new RoofCell(loaded.plan,at,Collections.singletonList(beam),Collections.emptyList()),0).boxes.size(),mesh.boxes.size());
        }
    }
}
