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
    private final int[] data;
    private final int hash;
    public SnowSurface(int[] packed){
        if(packed.length>4096)throw new IllegalArgumentException("Snow surface too large");
        for(int i=0;i<packed.length;){int n=packed[i++];if(n<3||n>16||i+n*3>packed.length)throw new IllegalArgumentException("Invalid snow face");for(int k=0;k<n*3;k++)if(packed[i+k]<0||packed[i+k]>32)throw new IllegalArgumentException("Snow face outside cell");i+=n*3;}
        data=packed.clone();hash=Arrays.hashCode(data);
    }
    public int[] packed(){return data.clone();}
    public boolean empty(){return data.length==0;}
    public List<double[][]> faces(){List<double[][]> out=new ArrayList<>();for(int i=0;i<data.length;){int count=data[i++];double[][] p=new double[count][3];for(int k=0;k<count;k++)for(int a=0;a<3;a++)p[k][a]=data[i++]/32.0;out.add(p);}return out;}
    public static SnowSurface of(List<double[][]> faces){List<Integer> out=new ArrayList<>();for(double[][] face:faces){List<int[]> points=new ArrayList<>();for(double[] p:face){int[] q={(int)Math.round(p[0]*32),(int)Math.round(p[1]*32),(int)Math.round(p[2]*32)};if(points.isEmpty()||!Arrays.equals(points.get(points.size()-1),q))points.add(q);}if(points.size()>1&&Arrays.equals(points.get(0),points.get(points.size()-1)))points.remove(points.size()-1);if(points.size()<3)continue;out.add(points.size());for(int[] p:points)for(int q:p)out.add(Math.max(0,Math.min(32,q)));}int[] packed=new int[out.size()];for(int i=0;i<packed.length;i++)packed[i]=out.get(i);return new SnowSurface(packed);}
    public static boolean candidate(IBlockState s){return s.getBlock() instanceof RoofBlock||SmartThatchBlock.owner(s)||s.getBlock() instanceof RoofFrameBlock;}
    public static boolean available(World world,BlockPos pos){if(!world.isBlockLoaded(pos))return false;IBlockState s=world.getBlockState(pos);return !(s.getBlock() instanceof RoofBlock||SmartThatchBlock.owner(s))||world.isAreaLoaded(pos.add(-2,0,-2),pos.add(2,0,2),false);}
    public static SnowSurface at(World world,BlockPos pos){
        if(!available(world,pos))return EMPTY;
        IBlockState state=world.getBlockState(pos);List<double[][]> faces=new ArrayList<>();
        if(SmartThatchBlock.owner(state)){for(ThatchGeometry.Face f:((SmartThatchBlock)state.getBlock()).mesh(world,pos).faces){if(f.surface&&f.normal[1]>.01)faces.add(f.vertices);}}
        else if(state.getBlock() instanceof RoofBlock){
            RoofBlock roof=(RoofBlock)state.getBlock();EnumFacing facing=state.getValue(RoofBlock.FACING);
            if(roof instanceof TrimmedRoofBlock){TrimmedRoofBlock trim=(TrimmedRoofBlock)roof;boolean right=state.getPropertyKeys().contains(TrimmedRoofBlock.RIGHT)&&state.getValue(TrimmedRoofBlock.RIGHT);for(RoofTrimGeometry.Section s:RoofTrimGeometry.sections(trim.kind,right)){double[][] p={{s.x0,RoofTrimGeometry.height(trim.kind,s.x0,s.z0),s.z0},{s.x0,RoofTrimGeometry.height(trim.kind,s.x0,s.z1),s.z1},{s.x1,RoofTrimGeometry.height(trim.kind,s.x1,s.z1),s.z1},{s.x1,RoofTrimGeometry.height(trim.kind,s.x1,s.z0),s.z0}};for(int i=0;i<p.length;i++)p[i]=RoofGeometry.rotate(p[i][0],p[i][1],p[i][2],facing);faces.add(p);}}
            else for(double[][] f:RoofGeometry.top(roof.geometryShape(roof.getActualState(state,world,pos)),roof.isRidge())){double[][] p=new double[f.length][];for(int i=0;i<f.length;i++)p[i]=RoofGeometry.rotate(f[i][0],f[i][1],f[i][2],facing);faces.add(p);}
        }else if(state.getBlock() instanceof RoofFrameBlock){RoofCell cell=RoofFrameBlock.cell(world,pos);if(cell!=null&&cell.windows.isEmpty())for(RoofMeshes.Face f:RoofFrameBlock.mesh(state,world,pos).faces)if(f.skin&&f.normal[1]>.01&&(f.kind<0||f.kind==RoofPart.COVER&&f.material>0)){boolean cut=true;for(double[] v:f.vertices)if(v[1]<1-1e-8)cut=false;RoofCell above=world.isBlockLoaded(pos.up())?RoofFrameBlock.cell(world,pos.up()):null;if(!cut||above==null||!above.plan.equals(cell.plan))faces.add(f.vertices);}}
        return faces.isEmpty()?EMPTY:of(faces);
    }
    @Override public int hashCode(){return hash;}
    @Override public boolean equals(Object other){return other instanceof SnowSurface&&Arrays.equals(data,((SnowSurface)other).data);}
}
