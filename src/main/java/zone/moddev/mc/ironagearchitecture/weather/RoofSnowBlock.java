package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.*;
import net.minecraft.entity.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraftforge.common.property.*;

/** Occupies only otherwise empty cells. It never forwards mining to the roof. */
public final class RoofSnowBlock extends Block {
    public RoofSnowBlock(){super(Material.SNOW);setHardness(.1f);setSoundType(SoundType.SNOW);setLightOpacity(0);}
    @Override protected BlockStateContainer createBlockState(){return new ExtendedBlockState(this,new IProperty<?>[0],new IUnlistedProperty<?>[]{SnowView.PROPERTY});}
    @Override public IBlockState getExtendedState(IBlockState s,IBlockAccess w,BlockPos p){return ((IExtendedBlockState)s).withProperty(SnowView.PROPERTY,SnowView.at(w,p));}
    @Override public boolean canRenderInLayer(IBlockState s,net.minecraft.util.BlockRenderLayer l){return l==net.minecraft.util.BlockRenderLayer.SOLID||l==net.minecraft.util.BlockRenderLayer.CUTOUT_MIPPED;}
    @Override public int getPackedLightmapCoords(IBlockState s,IBlockAccess w,BlockPos p){return zone.moddev.mc.ironagearchitecture.block.SmartLighting.packed(w,p);}
    @Override public boolean isOpaqueCube(IBlockState s){return false;}
    @Override public boolean isFullCube(IBlockState s){return false;}
    @Override public boolean isSideSolid(IBlockState s,IBlockAccess w,BlockPos p,EnumFacing side){return false;}
    @Override public boolean isReplaceable(IBlockAccess w,BlockPos p){return true;}
    @Override public AxisAlignedBB getCollisionBoundingBox(IBlockState s,World w,BlockPos p){return NULL_AABB;}
    @Override public AxisAlignedBB getBoundingBox(IBlockState s,IBlockAccess w,BlockPos p){AxisAlignedBB result=null;for(AxisAlignedBB b:SnowView.at(w,p).boxes())result=result==null?b:result.union(b);return result==null?new AxisAlignedBB(0,0,0,1,1,1):result;}
    @Override public void addCollisionBoxToList(IBlockState s,World w,BlockPos p,AxisAlignedBB query,List<AxisAlignedBB> out,@Nullable Entity entity){zone.moddev.mc.ironagearchitecture.roof.RoofMeshes.addCollisionBoxes(SnowView.at(w,p).boxes(),p,query,out);}
    @Override public RayTraceResult collisionRayTrace(IBlockState s,World w,BlockPos p,Vec3d a,Vec3d b){return SnowView.at(w,p).trace(p,a,b,null);}
    @Override public List<ItemStack> getDrops(IBlockAccess w,BlockPos p,IBlockState s,int fortune){return Collections.emptyList();}
    @Override public Item getItemDropped(IBlockState s,Random r,int fortune){return null;}
    @Override public ItemStack getPickBlock(IBlockState s,RayTraceResult hit,World w,BlockPos p,EntityPlayer player){return null;}
    @Override public void breakBlock(World w,BlockPos p,IBlockState s){SnowRuntime.obstructed(w,p);super.breakBlock(w,p,s);}
    @Override public void neighborChanged(IBlockState s,World w,BlockPos p,Block b){SnowRuntime.edited(w,p);}
    @Override public boolean removedByPlayer(IBlockState s,World w,BlockPos p,EntityPlayer player,boolean harvest){return false;}
}
