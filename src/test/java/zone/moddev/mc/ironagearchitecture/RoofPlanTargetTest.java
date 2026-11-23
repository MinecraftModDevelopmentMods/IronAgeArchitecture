package zone.moddev.mc.ironagearchitecture;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import org.junit.Test;
import static org.junit.Assert.*;
import zone.moddev.mc.ironagearchitecture.roof.*;

public class RoofPlanTargetTest {
    private RoofPlan plan(boolean axis){RoofPlan p=new RoofPlan();p.minX=p.minZ=0;p.maxX=7;p.maxZ=9;p.floorY=64;p.alongX=axis;return RoofPlanner.solve(p);}
    @Test public void gablePreviewCanBeClickedFromEitherSideInEveryFacing(){for(boolean axis:new boolean[]{false,true})for(int end=0;end<2;end++)for(int side:new int[]{-1,1}){RoofPlan p=plan(axis);EnumFacing face=RoofGableWindows.facing(p,end);BlockPos at=axis?new BlockPos(RoofGableWindows.plane(p,end),66,3):new BlockPos(3,66,RoofGableWindows.plane(p,end));Vec3d centre=new Vec3d(at).addVector(.5,.5,.5),normal=new Vec3d(face.getFrontOffsetX(),0,face.getFrontOffsetZ());RayTraceResult hit=RoofPlanTarget.trace(p,centre.add(normal.scale(side*2)),centre.add(normal.scale(-side*2)),true);assertNotNull(hit);assertEquals(at,hit.getBlockPos());assertTrue(hit.hitInfo instanceof Integer);}}
    @Test public void openEndsHaveNoImaginaryTargetBeforePreparation(){RoofPlan p=plan(false);p.gableFill[0]=p.gableFill[1]=0;RoofPlanner.solve(p);assertNull(RoofPlanTarget.trace(p,new Vec3d(3.5,66.5,-2),new Vec3d(3.5,66.5,3),true));}
    @Test public void shortRaysDoNotSelectDistantGables(){RoofPlan p=plan(false);assertNull(RoofPlanTarget.trace(p,new Vec3d(3.5,66.5,-3),new Vec3d(3.5,66.5,-2),true));}
    @Test public void preparationChoosesTheEndBeingFaced(){for(boolean axis:new boolean[]{false,true}){RoofPlan p=plan(axis);Vec3d eyes=axis?new Vec3d(4,66,3):new Vec3d(3,66,4);assertEquals(0,RoofPlanTarget.nearEnd(p,eyes,axis?new Vec3d(-1,0,0):new Vec3d(0,0,-1)));assertEquals(1,RoofPlanTarget.nearEnd(p,eyes,axis?new Vec3d(1,0,0):new Vec3d(0,0,1)));}}
    @Test public void gableTargetingKeepsRooflightsSeparate(){RoofPlan p=plan(false);RoofFeature f=new RoofFeature();f.id=3;f.type=RoofFeature.WINDOW;p.features.add(f);RoofPart part=new RoofPart("window:3:0",BlockPos.ORIGIN,RoofPart.WINDOW,0,new int[0]);assertFalse(RoofPlanTarget.gable(p,part));f.type=RoofFeature.GABLE_WINDOW;assertTrue(RoofPlanTarget.gable(p,part));}
    @Test public void rooflightMayCrossAnInactiveMansardSplit(){RoofPlan p=plan(false);RoofFeature f=new RoofFeature();f.id=1;f.type=RoofFeature.WINDOW;f.u=1;f.v=2;f.width=1;f.height=1;p.features.add(f);assertTrue(RoofPlanner.solve(p).error,p.valid());}
    @Test public void rooflightStillRejectsARealMansardBend(){RoofPlan p=plan(false);p.mansard=1;RoofFeature f=new RoofFeature();f.id=1;f.type=RoofFeature.WINDOW;f.u=1;f.v=2;f.width=1;f.height=1;p.features.add(f);assertFalse(RoofPlanner.solve(p).valid());assertTrue(p.error.contains("mansard break"));}
}
