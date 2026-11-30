package zone.moddev.mc.ironagearchitecture;

import java.util.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import org.junit.Test;
import static org.junit.Assert.*;
import zone.moddev.mc.ironagearchitecture.block.*;
import zone.moddev.mc.ironagearchitecture.weather.*;

public class RoofSnowTest {
    private static SnowSurface surface(RoofShape shape,boolean ridge,EnumFacing facing){List<double[][]> out=new ArrayList<>();for(double[][] f:RoofGeometry.top(shape,ridge)){double[][] p=new double[f.length][];for(int i=0;i<f.length;i++)p[i]=RoofGeometry.rotate(f[i][0],f[i][1],f[i][2],facing);out.add(p);}return SnowSurface.of(out);}
    private static double volume(SnowMesh mesh){double v=0;for(double[][] f:mesh.faces)for(int i=1;i+1<f.length;i++){double[] a=f[0],b=f[i],c=f[i+1];v+=(a[0]*(b[1]*c[2]-b[2]*c[1])+a[1]*(b[2]*c[0]-b[0]*c[2])+a[2]*(b[0]*c[1]-b[1]*c[0]))/6;}return v;}
    @Test public void depthsIncludeFrostAndEightVanillaLayers(){assertEquals(0,SnowMesh.depth(0),0);assertEquals(1.0/32,SnowMesh.depth(1),0);for(int i=2;i<=9;i++)assertEquals((i-1)/8.0,SnowMesh.depth(i),0);}
    @Test public void clippedSnowPreservesVolumeForEveryRoofCornerAndFacing(){for(RoofShape shape:RoofShape.values())for(EnumFacing f:EnumFacing.HORIZONTALS)for(int level:new int[]{1,2,5,9}){SnowSurface s=surface(shape,false,f);double sum=0;for(int offset=0;offset<=1;offset++){SnowMesh m=SnowMesh.get(s,level,offset,0);sum+=volume(m);for(double[][] face:m.faces){assertNotNull(SnowMesh.normal(face));for(double[] p:face)for(double q:p)assertTrue(q>=-1e-7&&q<=1+1e-7);}}assertEquals(shape+" "+f+" "+level,SnowMesh.depth(level),sum,1e-7);}}
    @Test public void ridgesHaveClosedSnowCapsAndPreserveThickness(){for(EnumFacing f:EnumFacing.HORIZONTALS)for(int level:new int[]{2,5,9}){SnowSurface s=surface(RoofShape.STRAIGHT,true,f);double sum=0;for(int dy=0;dy<=1;dy++)sum+=volume(SnowMesh.get(s,level,dy,0));assertEquals(SnowMesh.depth(level),sum,1e-7);}}
    @Test public void frostIsSelectableButHasNoCollision(){SnowSurface s=surface(RoofShape.STRAIGHT,false,EnumFacing.NORTH);SnowMesh m=SnowMesh.get(s,1,0,0);assertTrue(m.boxes.isEmpty());RayTraceResult hit=m.trace(BlockPos.ORIGIN,new Vec3d(.5,2,.5),new Vec3d(.5,-1,.5));assertNotNull(hit);assertEquals(.5+1.0/32,hit.hitVec.yCoord,1e-8);assertEquals(9001,hit.subHit);}
    @Test public void fullDepthHasCollisionAndTargetingInTheUpperCell(){SnowSurface s=surface(RoofShape.STRAIGHT,false,EnumFacing.NORTH);SnowMesh upper=SnowMesh.get(s,9,1,0);assertFalse(upper.boxes.isEmpty());RayTraceResult hit=upper.trace(new BlockPos(0,1,0),new Vec3d(.5,3,.5),new Vec3d(.5,0,.5));assertNotNull(hit);assertEquals(1.5,hit.hitVec.yCoord,1e-8);}
    @Test public void conservativeCollisionStaysWithinASixteenthOfTheSlope(){SnowSurface s=surface(RoofShape.STRAIGHT,false,EnumFacing.NORTH);for(int dy=0;dy<=1;dy++)for(AxisAlignedBB b:SnowMesh.get(s,5,dy,0).boxes){assertTrue(b.minY>=0&&b.maxY<=1);double expectedLo=Math.max(0,1-b.maxZ-dy),expectedHi=Math.min(1,1-b.minZ+.5-dy);assertEquals(expectedLo,b.minY,1.0/16+1e-8);assertEquals(expectedHi,b.maxY,1.0/16+1e-8);}}
    @Test public void quantisedSurfacesAreStableAndDefensivelyCopied(){SnowSurface s=surface(RoofShape.OUTER_LEFT,false,EnumFacing.EAST);int[] data=s.packed();SnowSurface copy=new SnowSurface(data);Arrays.fill(data,0);assertEquals(s,copy);assertEquals(s.hashCode(),copy.hashCode());}
    @Test public void previousSnowRecordsRetainDepthAndProgress(){
        BlockPos pos=new BlockPos(-17,93,32);SnowSurface profile=surface(RoofShape.STRAIGHT,false,EnumFacing.SOUTH);
        NBTTagCompound tag=new NBTTagCompound();tag.setLong("pos",pos.toLong());tag.setByte("level",(byte)8);
        tag.setByte("mask",(byte)6);tag.setByte("edges",(byte)5);tag.setInteger("age",735);tag.setIntArray("surface",profile.packed());
        SnowRuntime.Node restored=SnowRuntime.Node.read(tag);
        assertEquals(pos,restored.pos);assertEquals(8,restored.level);assertEquals(6,restored.mask);assertEquals(5,restored.edges);
        assertEquals(735,restored.age);assertEquals(profile,restored.surface);
    }
    @Test(expected=IllegalArgumentException.class) public void invalidDepthIsRejected(){NBTTagCompound n=new NBTTagCompound();n.setByte("level",(byte)10);SnowRuntime.Node.read(n);}
    @Test(expected=IllegalArgumentException.class) public void outOfCellSurfaceIsRejected(){new SnowSurface(new int[]{3,0,0,0,33,0,0,0,0,32});}
    @Test(expected=IllegalArgumentException.class) public void truncatedSurfaceIsRejected(){new SnowSurface(new int[]{4,0,0,0});}
    @Test public void emptySnowNeverProducesFragments(){assertSame(SnowMesh.EMPTY,SnowMesh.get(SnowSurface.EMPTY,9,0,15));assertSame(SnowMesh.EMPTY,SnowMesh.get(surface(RoofShape.STRAIGHT,false,EnumFacing.NORTH),0,0,0));}
    @Test public void snowClippedByACeilingCannotRefundAFullBlocksWorth(){SnowSurface s=surface(RoofShape.STRAIGHT,false,EnumFacing.NORTH);assertEquals(.5,SnowMesh.get(s,9,0,0).volume(),1e-8);assertEquals(.5,SnowMesh.get(s,9,1,0).volume(),1e-8);}
    @Test public void iciclesUseTheActualHalfCellEave(){SnowSurface s=SnowSurface.of(Collections.singletonList(new double[][]{{0,.25,.5},{0,.75,1},{1,.75,1},{1,.25,.5}}));int edge=1<<EnumFacing.NORTH.getHorizontalIndex();assertTrue(SnowMesh.occupies(s,9,-1,edge));SnowMesh below=SnowMesh.get(s,9,-1,edge);assertFalse(below.faces.isEmpty());assertTrue(below.boxes.isEmpty());}
    @Test public void aFlatPartialPanelDoesNotFillItsMissingCorner(){SnowSurface s=SnowSurface.of(Collections.singletonList(new double[][]{{0,.5,0},{0,.5,1},{1,.5,0}}));for(AxisAlignedBB b:SnowMesh.get(s,5,0,0).boxes)assertTrue((b.maxX+b.maxZ-1)/Math.sqrt(2)<=1.0/16+1e-8);}
}
