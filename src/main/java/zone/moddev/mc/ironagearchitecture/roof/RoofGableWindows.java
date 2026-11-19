package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import zone.moddev.mc.ironagearchitecture.block.WallGeometry;
import zone.moddev.mc.ironagearchitecture.block.WindowGeometry;

/** Gable openings use the existing paid casements and their shared geometry. */
public final class RoofGableWindows {
    private RoofGableWindows(){}
    public static EnumFacing facing(RoofPlan p,int end){return p.alongX?(end==0?EnumFacing.WEST:EnumFacing.EAST):(end==0?EnumFacing.NORTH:EnumFacing.SOUTH);}
    public static int plane(RoofPlan p,int end){return end==0?(p.alongX?p.minX:p.minZ)-p.wallInset:(p.alongX?p.maxX:p.maxZ)+p.wallInset;}
    public static int endAt(RoofPlan p,BlockPos at){int v=RoofDesignPlanner.v(p,at);for(int end=0;end<2;end++)if(v==plane(p,end))return end;return -1;}
    public static BlockPos owner(RoofPlan p,RoofFeature f,int row){return p.alongX?new BlockPos(plane(p,f.gableEnd),f.y+row,f.u):new BlockPos(f.u,f.y+row,plane(p,f.gableEnd));}
    public static boolean hinge(EnumFacing face,BlockPos at,Vec3d hit){EnumFacing inverse=face==EnumFacing.EAST?EnumFacing.WEST:face==EnumFacing.WEST?EnumFacing.EAST:face;return WallGeometry.rotate((hit.xCoord-at.getX())*16,0,(hit.zCoord-at.getZ())*16,inverse)[0]>=8;}
    public static boolean configure(RoofPlan p,RoofFeature f,RoofPart hit,RoofWindow clicked,int selected,BlockPos at,Vec3d point){
        RoofFeature previous=null;for(RoofFeature a:p.features)if(a.id==selected&&a.type==RoofFeature.GABLE_WINDOW)previous=a;
        BlockPos position=clicked==null?at:clicked.owner;
        int end=previous!=null?previous.gableEnd:RoofGables.part(hit)?endAt(p,position):-1;if(end<0)return false;
        f.type=RoofFeature.GABLE_WINDOW;f.gableEnd=end;f.parent=-1;f.width=1;f.u=previous==null?RoofDesignPlanner.u(p,position):previous.u;f.v=plane(p,end);f.y=previous==null?position.getY():previous.y;f.facing=facing(p,end).getHorizontalIndex();
        f.right=previous==null?hinge(facing(p,end),owner(p,f,0),point):previous.right;if(previous!=null)f.id=previous.id;
        if(previous==null){BlockPos root=owner(p,f,0);for(RoofCell c:p.cells.values())for(RoofWindow n:c.windows)if(n.vertical&&n.style==f.wood*4+f.finish*2+(f.diamond?0:1)&&n.facing==facing(p,end)&&n.owner.getX()==root.getX()&&n.owner.getZ()==root.getZ()&&(n.owner.getY()==f.y-1||n.owner.getY()==f.y+f.height))f.right=n.right;}
        validate(p,f);return true;
    }
    public static void validate(RoofPlan p,RoofFeature f){
        if(p.pitch<0||p.pitch>2)throw new IllegalArgumentException("Choose a valid roof pitch first.");
        if(f.gableEnd<0||f.gableEnd>1||RoofGables.material(p,f.gableEnd)<0)throw new IllegalArgumentException("Choose infill for this gable before adding a window.");
        int lo=(p.alongX?p.minZ:p.minX)-p.wallInset,hi=(p.alongX?p.maxZ:p.maxX)+1+p.wallInset;
        if(f.width!=1||f.u<lo||f.u+1>hi||f.y<p.floorY+1)throw new IllegalArgumentException("Keep the window within the gable wall above the attic floor.");
        double roof=Math.min(RoofDesignPlanner.surface(p,f.u),RoofDesignPlanner.surface(p,f.u+1))-.25;
        if(f.y+f.height>roof+1e-8)throw new IllegalArgumentException("Move the window lower or nearer the centre of the gable.");
        for(RoofFeature other:p.features)if(other!=f&&other.id!=f.id&&other.type==RoofFeature.GABLE_WINDOW&&other.gableEnd==f.gableEnd&&other.u==f.u&&other.y<f.y+f.height&&other.y+other.height>f.y)throw new IllegalArgumentException("Separate overlapping gable windows.");
    }
    public static boolean sameFrame(RoofWindow a,RoofWindow b){return a.vertical&&b.vertical&&a.facing==b.facing&&a.style/2==b.style/2;}
    public static boolean columnNeighbours(RoofWindow a,RoofWindow b){return a.id.equals(b.id)||sameFrame(a,b)&&a.style==b.style&&a.right==b.right&&a.owner.getX()==b.owner.getX()&&a.owner.getZ()==b.owner.getZ()&&Math.abs(a.owner.getY()-b.owner.getY())==1;}
    /** Join frames once while compiling the drawing; idle windows are never surveyed. */
    public static void join(RoofPlan p){
        Map<String,RoofWindow> units=new LinkedHashMap<>();for(RoofCell c:p.cells.values())for(RoofWindow w:c.windows)units.putIfAbsent(w.id,w.slice(w.owner));
        Map<BlockPos,RoofWindow> positions=new HashMap<>();for(RoofWindow w:units.values())if(w.vertical)positions.put(w.owner,w);
        for(RoofWindow w:new ArrayList<>(units.values()))if(w.vertical){int joins=0;RoofWindow up=positions.get(w.owner.up()),down=positions.get(w.owner.down()),left=positions.get(w.owner.offset(w.facing.rotateYCCW())),right=positions.get(w.owner.offset(w.facing.rotateY()));
            if(up!=null&&columnNeighbours(w,up))joins|=WindowGeometry.UP;if(down!=null&&columnNeighbours(w,down))joins|=WindowGeometry.DOWN;
            if(left!=null&&sameFrame(w,left))joins|=WindowGeometry.LEFT;if(right!=null&&sameFrame(w,right))joins|=WindowGeometry.RIGHT;
            units.put(w.id,w.withJoins(joins));
        }
        Map<Long,RoofCell> joined=RoofWindowGeometry.layout(p.id,p.cells,units.values());p.cells.clear();p.cells.putAll(joined);
    }
    public static Map<String,RoofWindow> column(RoofWindow target,Collection<RoofCell> cells){
        Map<String,RoofWindow> all=new LinkedHashMap<>(),out=new LinkedHashMap<>();for(RoofCell c:cells)for(RoofWindow w:c.windows)all.putIfAbsent(w.id,w.slice(w.owner));
        ArrayDeque<RoofWindow> pending=new ArrayDeque<>();pending.add(target);while(!pending.isEmpty()){RoofWindow next=pending.removeFirst();if(out.putIfAbsent(next.id,next.slice(next.owner))!=null)continue;for(RoofWindow w:all.values())if(!out.containsKey(w.id)&&columnNeighbours(next,w))pending.add(w);}
        out.keySet().retainAll(all.keySet());return out;
    }
}
