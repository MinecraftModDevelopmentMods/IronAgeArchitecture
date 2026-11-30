package zone.moddev.mc.ironagearchitecture.probe;

import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.*;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import zone.moddev.mc.ironagearchitecture.*;
import zone.moddev.mc.ironagearchitecture.block.*;
import zone.moddev.mc.ironagearchitecture.roof.*;
import zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench.Desk;

final class FloorInsetProbe {
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    private static boolean floor(WorldServer w,BlockPos at){return w.getBlockState(at).getBlock() instanceof JettyFloorBlock;}
    private static void finish(Desk d){for(int i=0;d.active&&i<4096;i++)require(RoofDesignConstruction.step(d),d.status);require(!d.active,"floor job finishes");}
    static void check(WorldServer w,EntityPlayer player){for(int wood=0;wood<6;wood++)check(w,player,wood);}
    private static void check(WorldServer w,EntityPlayer player,int wood){
        int x=1900+wood*32,z=1900;Desk d=WorkbenchProbe.floor(w,x,z,10,8,wood);
        IBlockState wall=wood%2==0?ArchitectureBlocks.SMART_COB.getStateFromMeta(1):ArchitectureBlocks.findSmart(ArchitectureBlocks.WOODS[wood],0).getDefaultState();
        IBlockState board=ArchitectureBlocks.findFloor(ArchitectureBlocks.WOODS[wood],FloorShape.FULL,null).getStateFromMeta((wood%4)|((wood%2)<<2));
        Map<BlockPos,IBlockState> walls=new HashMap<>();
        for(int a=x;a<x+10;a++)for(int b=z;b<z+8;b++){
            BlockPos at=new BlockPos(a,80,b);w.setBlockState(at,board,3);
            if(a==x||a==x+9||b==z||b==z+7){w.setBlockState(at.down(),wall,3);walls.put(at.down(),wall);}else w.setBlockToAir(at.down());
        }
        BlockPos inner=new BlockPos(x+2,80,z+2);
        if(wood==1){IBlockState braced=ArchitectureBlocks.findFloor(ArchitectureBlocks.WOODS[wood],FloorShape.FULL,net.minecraft.util.EnumFacing.WEST).getDefaultState();w.setBlockState(inner,braced,3);board=braced;}
        if(wood==2){BlockPos pane=new BlockPos(x+4,79,z);w.setBlockState(pane.down(),wall,3);IBlockState window=ArchitectureBlocks.findWindow(ArchitectureBlocks.WOODS[wood],0,false,true,false).getDefaultState();w.setBlockState(pane,window,3);walls.put(pane,window);}
        if(wood==4)w.setBlockState(inner.down(),w.getBlockState(inner),3);
        if(wood==5)w.setBlockToAir(inner);
        IBlockState innerBefore=w.getBlockState(inner);int original=wood==5?79:80;
        RoofConstruction.detect(d);require(d.drawing.wallInset==0,"wall-top floor detected");
        RoofFeature window=new RoofFeature();window.id=1;window.type=RoofFeature.GABLE_WINDOW;window.u=z+3;window.width=1;window.y=81;window.gableEnd=0;d.drawing.features.add(window);RoofPlanner.solve(d.drawing);require(d.drawing.valid(),d.drawing.error);
        if(wood==0){player.capabilities.isCreativeMode=true;require(RoofConstruction.start(d,player),d.status);finish(d);d.roofing=2;require(RoofCovering.start(d,player),d.status);finish(d);player.capabilities.isCreativeMode=false;}
        UUID owner=d.clipboardOwner;d.give(new ItemStack(Items.IRON_INGOT,7));BlockPos bench=d.getPos();
        if(wood==0){EntityPig pig=new EntityPig(w);pig.setPosition(inner.getX()+.5,79.7,inner.getZ()+.5);w.spawnEntity(pig);require(!RoofFloorInset.quote(d,player).error.isEmpty(),"entity clearance checked before fitting");pig.setDead();w.removeEntity(pig);}
        if(wood==3){w.setBlockState(inner.down(),Blocks.STONE.getDefaultState(),3);require(RoofFloorInset.quote(d,player).error.contains("beneath"),"ordinary blocks are never overwritten");w.setBlockToAir(inner.down());}
        if(wood==4){w.setBlockState(inner.up(),ArchitectureBlocks.ARCHITECTS_WORKBENCH.getDefaultState(),3);require(RoofFloorInset.quote(d,player).error.contains("other workbench"),"another bench cannot be left unsupported");w.setBlockToAir(inner.up());}
        RoofFloorInset.Plan quote=RoofFloorInset.quote(d,player);require(quote.error.isEmpty(),quote.error);int returned=quote.returned;
        require(RoofFloorInset.start(d,player),d.status);
        if(wood==0){
            for(int i=0;i<4;i++)require(RoofDesignConstruction.step(d),d.status);
            NBTTagCompound saved=d.writeToNBT(new NBTTagCompound());d.invalidate();Desk loaded=new Desk();loaded.readFromNBT(saved);w.setTileEntity(bench,loaded);d=loaded;d.onLoad();
            require(d.index==4&&d.job.floorInset!=null,"saved floor job retains progress");
            RoofConstruction.cancel(d);require(RoofFloorInset.start(d,player),"cancelled floor conversion resumes from its physical pieces: "+d.status);
        }
        finish(d);
        require(w.getTileEntity(bench)==null&&w.getTileEntity(bench.down())==d,"same workbench relocated one block down");
        require(owner.equals(d.clipboardOwner)&&d.getStackInSlot(27)!=null&&d.count(Items.IRON_INGOT,0)==7,"inventory and owned clipboard survive the move");
        require(d.drawing.floorY==79&&d.drawing.width()==8&&d.drawing.length()==6&&d.drawing.wallInset==1,"inset drawing matches physical floor");
        require(d.drawing.features.get(0).y==80,"gable window drawing moves with the roof");
        require(RoofSupports.ring(w,d.drawing)&&RoofSupports.validate(w,d.drawing).isEmpty(),"floor fits between the original walls");
        for(Map.Entry<BlockPos,IBlockState> e:walls.entrySet())require(e.getValue().equals(w.getBlockState(e.getKey())),"walls and lower windows unchanged");
        int lower=0,upper=0;
        for(int a=x;a<x+10;a++)for(int b=z;b<z+8;b++){if(floor(w,new BlockPos(a,79,b)))lower++;if(floor(w,new BlockPos(a,80,b)))upper++;}
        int count=d.count(Item.getItemFromBlock(ArchitectureBlocks.findFloor(ArchitectureBlocks.WOODS[wood],FloorShape.FULL,null)),0);
        require(upper==0&&count==returned&&lower+count==original+(wood==4?1:0),"floor pieces conserved without an exposed upper perimeter");
        if(wood!=5)require(innerBefore.equals(w.getBlockState(inner.down())),"floor orientation, wood and bracket preserved");
        else require(w.isAirBlock(inner.down()),"stairwell opening preserved");
        require(!RoofFloorInset.quote(d,player).error.isEmpty(),"already inset floor cannot be lowered again");
        if(wood==0){RoofDesignConstruction.Quote repair=RoofDesignConstruction.quote(d,d.drawing,player);require(repair.error.isEmpty(),repair.error);require(repair.additions.units()==0,"lowered roof reuses its paid materials");require(RoofConstruction.start(d,player),d.status);finish(d);for(RoofCell c:RoofDeconstruction.owned(d).values())for(RoofPart p:c.parts)if(p.kind==RoofPart.COVER)require(p.material==2,"existing slate preserved in the rebuilt roof");}
    }
}
