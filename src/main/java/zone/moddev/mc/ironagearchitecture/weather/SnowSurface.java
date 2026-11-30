package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import zone.moddev.mc.ironagearchitecture.block.*;
import zone.moddev.mc.ironagearchitecture.roof.*;

/** Quantised, immutable upper faces. No owners, prices or world references in mesh keys. */
public final class SnowSurface {
    public static final SnowSurface EMPTY=new SnowSurface(new int[0]);
    private static final Map<CoverKey,SnowSurface> COVERS=Collections.synchronizedMap(
            new LinkedHashMap<CoverKey,SnowSurface>(128,.75f,true) {
                @Override protected boolean removeEldestEntry(Map.Entry<CoverKey,SnowSurface> eldest){return size()>1024;}
            });
    // Roof cells own immutable geometry arrays. Keys retain the covering only.
    private static final class CoverKey {
        final int[] geometry;
        final boolean thick,hideCaps;
        final int hash;
        CoverKey(int[] geometry,boolean thick,boolean hideCaps){
            this.geometry=geometry;this.thick=thick;this.hideCaps=hideCaps;
            hash=31*Arrays.hashCode(geometry)+(thick?2:0)+(hideCaps?1:0);
        }
        @Override public int hashCode(){return hash;}
        @Override public boolean equals(Object o){
            if(!(o instanceof CoverKey))return false;
            CoverKey other=(CoverKey)o;
            return thick==other.thick && hideCaps==other.hideCaps && Arrays.equals(geometry,other.geometry);
        }
    }
    private static final Map<SnowSurface,SnowSurface> SHARED=new LinkedHashMap<SnowSurface,SnowSurface>(512,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<SnowSurface,SnowSurface> eldest){return size()>512;}
    };
    private final int[] data;
    private final int hash;
    final double minY,maxY;
    // Derived once for surfaces with exposed edges. Contains no world or owner references.
    volatile double[][] icicleAnchors;
    public SnowSurface(int[] packed){
        this(packed,true);
    }
    private SnowSurface(int[] packed,boolean copy){
        if(packed.length>4096)throw new IllegalArgumentException("Snow surface too large");
        for(int i=0;i<packed.length;){int n=packed[i++];if(n<3||n>16||i+n*3>packed.length)throw new IllegalArgumentException("Invalid snow face");for(int k=0;k<n*3;k++)if(packed[i+k]<0||packed[i+k]>32)throw new IllegalArgumentException("Snow face outside cell");i+=n*3;}
        data=copy?packed.clone():packed;hash=Arrays.hashCode(data);
        int lo=64,hi=-32;
        for(int i=0;i<data.length;){
            int end=i+1+3*data[i];
            for(int y=i+2;y<end;y+=3){lo=Math.min(lo,data[y]);hi=Math.max(hi,data[y]);}
            i=end;
        }
        minY=lo/32.0;maxY=hi/32.0;
    }
    /** The caller owns the input array. Only retained descriptors own a private copy. */
    public static SnowSurface shared(int[] packed){
        return shared(packed,false);
    }
    private static SnowSurface shared(int[] packed,boolean owned){
        if(packed.length==0)return EMPTY;
        SnowSurface lookup=new SnowSurface(packed,false);
        synchronized(SHARED){
            SnowSurface found=SHARED.get(lookup);
            if(found!=null)return found;
            SnowSurface retained=owned?lookup:new SnowSurface(packed);
            SHARED.put(retained,retained);
            return retained;
        }
    }
    public int packedLength(){return data.length;}
    void writePacked(io.netty.buffer.ByteBuf buffer){for(int value:data)buffer.writeByte(value);}
    void copyTo(byte[] destination,int offset){for(int value:data)destination[offset++]=(byte)value;}
    public int[] packed(){return data.clone();}
    public boolean empty(){return data.length==0;}
    public List<double[][]> faces(){List<double[][]> out=new ArrayList<>();for(int i=0;i<data.length;){int count=data[i++];double[][] p=new double[count][3];for(int k=0;k<count;k++)for(int a=0;a<3;a++)p[k][a]=data[i++]/32.0;out.add(p);}return out;}
    public static SnowSurface of(List<double[][]> faces){
        int capacity=0;
        for(double[][] face:faces)capacity+=1+face.length*3;
        int[] packed=new int[capacity];int end=0;
        for(double[][] face:faces){
            int start=end++;
            for(double[] point:face){
                int x=(int)Math.round(point[0]*32),y=(int)Math.round(point[1]*32),z=(int)Math.round(point[2]*32);
                if(end>start+1&&packed[end-3]==x&&packed[end-2]==y&&packed[end-1]==z)continue;
                packed[end++]=x;packed[end++]=y;packed[end++]=z;
            }
            if(end>start+4&&packed[start+1]==packed[end-3]&&packed[start+2]==packed[end-2]&&packed[start+3]==packed[end-1])end-=3;
            int count=(end-start-1)/3;
            if(count<3){end=start;continue;}
            packed[start]=count;
            for(int i=start+1;i<end;i++)packed[i]=Math.max(0,Math.min(32,packed[i]));
        }
        if(end==0)return EMPTY;
        return shared(end==capacity?packed:Arrays.copyOf(packed,end),true);
    }
    public static boolean candidate(IBlockState s){return s.getBlock() instanceof RoofBlock||SmartThatchBlock.owner(s)||s.getBlock() instanceof RoofFrameBlock;}
    private static SnowSurface covering(int[] geometry,boolean thick,boolean hideCaps){
        if(geometry.length==0)return EMPTY;
        CoverKey key=new CoverKey(geometry,thick,hideCaps);
        SnowSurface surface=COVERS.get(key);
        if(surface!=null)return surface;
        List<double[][]> upper=new ArrayList<>();
        for(RoofMeshes.Face face:RoofMeshes.coveringFaces(geometry,thick)){
            if(face.normal[1]<=.01)continue;
            boolean cap=true;
            for(double[] v:face.vertices)if(v[1]<1-1e-8){cap=false;break;}
            if(!hideCaps||!cap)upper.add(face.vertices);
        }
        surface=of(upper);
        COVERS.put(key,surface);
        return surface;
    }
    static SnowSurface frame(RoofCell cell,int cover,boolean samePlanAbove){
        if(cell==null || !cell.windows.isEmpty() || !cell.coverable())return EMPTY;
        if(!cell.designed)return cover>0?covering(cell.skin,cover==1,samePlanAbove):EMPTY;
        SnowSurface first=EMPTY;
        List<SnowSurface> more=null;
        int length=0;
        for(int i=0;i<cell.parts.size();i++){
            RoofPart p=cell.parts.get(i);
            if(p.kind!=RoofPart.COVER || p.material<=0)continue;
            SnowSurface piece=covering(p.data,p.material==1,samePlanAbove);
            if(piece.empty())continue;
            length+=piece.data.length;
            if(first.empty())first=piece;
            else{
                if(more==null)more=new ArrayList<>();
                more.add(piece);
            }
        }
        if(more==null)return first;
        int[] joined=Arrays.copyOf(first.data,length);
        int offset=first.data.length;
        for(SnowSurface piece:more){
            System.arraycopy(piece.data,0,joined,offset,piece.data.length);
            offset+=piece.data.length;
        }
        return shared(joined,true);
    }
    public static boolean available(World world,BlockPos pos){if(!world.isBlockLoaded(pos))return false;IBlockState s=world.getBlockState(pos);return !(s.getBlock() instanceof RoofBlock||SmartThatchBlock.owner(s))||world.isAreaLoaded(pos.add(-2,0,-2),pos.add(2,0,2),false);}
    public static SnowSurface at(World world,BlockPos pos){
        if(!available(world,pos))return EMPTY;
        IBlockState state=world.getBlockState(pos);
        if(state.getBlock() instanceof RoofFrameBlock){
            RoofCell cell=RoofFrameBlock.cell(world,pos);
            if(cell==null || !cell.windows.isEmpty() || !cell.coverable())return EMPTY;
            BlockPos up=pos.up();
            RoofCell above=world.isBlockLoaded(up)?RoofFrameBlock.cell(world,up):null;
            return frame(cell,RoofFrameBlock.cover(state),above!=null && above.plan.equals(cell.plan));
        }
        List<double[][]> faces=new ArrayList<>();
        if(SmartThatchBlock.owner(state)){for(ThatchGeometry.Face f:((SmartThatchBlock)state.getBlock()).mesh(world,pos).faces){if(f.surface&&f.normal[1]>.01)faces.add(f.vertices);}}
        else if(state.getBlock() instanceof RoofBlock){
            RoofBlock roof=(RoofBlock)state.getBlock();EnumFacing facing=state.getValue(RoofBlock.FACING);
            if(roof instanceof TrimmedRoofBlock){TrimmedRoofBlock trim=(TrimmedRoofBlock)roof;boolean right=state.getPropertyKeys().contains(TrimmedRoofBlock.RIGHT)&&state.getValue(TrimmedRoofBlock.RIGHT);for(RoofTrimGeometry.Section s:RoofTrimGeometry.sections(trim.kind,right)){double[][] p={{s.x0,RoofTrimGeometry.height(trim.kind,s.x0,s.z0),s.z0},{s.x0,RoofTrimGeometry.height(trim.kind,s.x0,s.z1),s.z1},{s.x1,RoofTrimGeometry.height(trim.kind,s.x1,s.z1),s.z1},{s.x1,RoofTrimGeometry.height(trim.kind,s.x1,s.z0),s.z0}};for(int i=0;i<p.length;i++)p[i]=RoofGeometry.rotate(p[i][0],p[i][1],p[i][2],facing);faces.add(p);}}
            else for(double[][] f:RoofGeometry.top(roof.geometryShape(roof.getActualState(state,world,pos)),roof.isRidge())){double[][] p=new double[f.length][];for(int i=0;i<f.length;i++)p[i]=RoofGeometry.rotate(f[i][0],f[i][1],f[i][2],facing);faces.add(p);}
        }
        return faces.isEmpty()?EMPTY:of(faces);
    }
    @Override public int hashCode(){return hash;}
    @Override public boolean equals(Object other){return other instanceof SnowSurface&&Arrays.equals(data,((SnowSurface)other).data);}
}
