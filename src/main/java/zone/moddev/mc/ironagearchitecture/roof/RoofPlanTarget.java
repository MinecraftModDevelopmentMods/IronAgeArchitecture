package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.util.math.*;

/** Exact preview targeting, shared by click handlers. No world access or render-time survey. */
public final class RoofPlanTarget {
    private RoofPlanTarget(){}
    public static boolean gable(RoofPlan p,RoofPart part){if(RoofGables.part(part))return true;if(part.kind==RoofPart.WINDOW){int id=RoofDrafts.featureId(part.id);for(RoofFeature f:p.features)if(f.id==id&&f.type==RoofFeature.GABLE_WINDOW)return true;}return false;}
    public static RayTraceResult trace(RoofPlan p,Vec3d from,Vec3d to,boolean gableOnly){RayTraceResult best=null;double distance=from.squareDistanceTo(to)+1e-8;for(Map.Entry<Long,RoofCell> e:p.cells.entrySet()){BlockPos at=BlockPos.fromLong(e.getKey());if(from.squareDistanceTo(new Vec3d(at).addVector(.5,.5,.5))>64)continue;RoofCell c=e.getValue();if(gableOnly&&c.parts.stream().noneMatch(part->gable(p,part)))continue;RayTraceResult hit=RoofMeshes.drawing(c).trace(at,from,to);if(hit==null)continue;if(gableOnly&&(!(hit.hitInfo instanceof Integer)||(Integer)hit.hitInfo<0||(Integer)hit.hitInfo>=c.parts.size()||!gable(p,c.parts.get((Integer)hit.hitInfo))))continue;double d=from.squareDistanceTo(hit.hitVec);if(d<distance){distance=d;best=hit;}}return best;}
    public static int nearEnd(RoofPlan p,Vec3d eyes,Vec3d look){double v=p.alongX?eyes.xCoord:eyes.zCoord,component=p.alongX?look.xCoord:look.zCoord;if(Math.abs(component)>.1){int end=component>0?1:0;double plane=RoofGableWindows.plane(p,end)+(end==1?1:0),t=(plane-v)/component;if(t>0&&t<=6.5)return end;}double a=RoofGableWindows.plane(p,0),b=RoofGableWindows.plane(p,1)+1;return Math.abs(v-a)<=Math.abs(v-b)?0:1;}
}
