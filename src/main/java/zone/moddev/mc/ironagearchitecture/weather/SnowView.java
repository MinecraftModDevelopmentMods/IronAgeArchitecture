package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.property.IUnlistedProperty;
import zone.moddev.mc.ironagearchitecture.IronAgeArchitecture;

/** Immutable chunk-baking input, shared by collision and selection. */
public final class SnowView {
    public static final SnowView EMPTY=new SnowView(Collections.emptyList());
    public static final IUnlistedProperty<SnowView> PROPERTY=new IUnlistedProperty<SnowView>(){public String getName(){return "roof_snow";}public boolean isValid(SnowView v){return v!=null;}public Class<SnowView> getType(){return SnowView.class;}public String valueToString(SnowView v){return "snow:"+v.pieces.size();}};
    public static final class Piece {
        public final BlockPos owner;private final SnowSurface surface;private final int level,offset,edges,drop;
        public Piece(BlockPos owner,SnowSurface surface,int level,int offset,int edges,int drop){this.owner=owner;this.surface=surface;this.level=level;this.offset=offset;this.edges=edges;this.drop=drop;}
        public SnowMesh mesh(){return SnowMesh.get(surface,level,offset,edges,drop);}
    }
    public final List<Piece> pieces;
    public SnowView(List<Piece> pieces){this.pieces=Collections.unmodifiableList(new ArrayList<>(pieces));}
    public static SnowView at(IBlockAccess access,BlockPos pos){return IronAgeArchitecture.proxy.snowView(access,pos);}
    public RayTraceResult trace(BlockPos pos,Vec3d a,Vec3d b,RayTraceResult base){RayTraceResult best=base;for(Piece p:pieces){RayTraceResult h=p.mesh().trace(pos,a,b);if(h!=null&&(best==null||a.squareDistanceTo(h.hitVec)<a.squareDistanceTo(best.hitVec)-1e-9))best=h;}return best;}
    public BlockPos owner(BlockPos pos,Vec3d a,Vec3d b){double distance=Double.POSITIVE_INFINITY;BlockPos best=null;for(Piece p:pieces){RayTraceResult h=p.mesh().trace(pos,a,b);if(h!=null&&a.squareDistanceTo(h.hitVec)<distance){best=p.owner;distance=a.squareDistanceTo(h.hitVec);}}return best;}
    public List<AxisAlignedBB> boxes(){if(pieces.isEmpty())return Collections.emptyList();if(pieces.size()==1)return pieces.get(0).mesh().boxes;List<AxisAlignedBB> out=new ArrayList<>();for(Piece p:pieces)out.addAll(p.mesh().boxes);return out;}
}
