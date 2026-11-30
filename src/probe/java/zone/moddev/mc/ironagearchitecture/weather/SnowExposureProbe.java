package zone.moddev.mc.ironagearchitecture.weather;

import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import zone.moddev.mc.ironagearchitecture.ArchitectureBlocks;
import zone.moddev.mc.ironagearchitecture.roof.RoofCell;
import zone.moddev.mc.ironagearchitecture.roof.RoofData;
import zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock;

/** Exercise the server's precipitation column with both kinds of roof and mixed overhead cells. */
public final class SnowExposureProbe {
    private SnowExposureProbe() {}

    public static void check(WorldServer world,BlockPos pos) {
        RoofData data=RoofData.get(world);
        RoofCell house=new RoofCell(new UUID(10,31),pos,new int[0],new int[0]);
        RoofCell neighbour=new RoofCell(new UUID(10,32),pos,new int[0],new int[0]);
        world.setBlockState(pos,RoofFrameBlock.state(0,1),2);
        data.put(world,pos,house);
        expect(world,pos,true,"open frame");
        world.setBlockState(pos.up(),ArchitectureBlocks.ROOF_SNOW.getDefaultState(),2);
        world.setBlockState(pos.up(2),RoofFrameBlock.state(0,1),2);
        data.put(world,pos.up(2),house);
        world.setBlockState(pos.up(4),RoofFrameBlock.state(0,1),2);
        data.put(world,pos.up(4),house);
        expect(world,pos,true,"snow helper and frames from the same plan");
        data.put(world,pos.up(4),neighbour);
        expect(world,pos,false,"another plan above a matching frame");
        data.put(world,pos.up(4),null);
        expect(world,pos,false,"overhead frame missing its descriptor");
        data.put(world,pos.up(4),house);
        data.put(world,pos,null);
        expect(world,pos,false,"lower frame missing its descriptor");
        world.setBlockState(pos,ArchitectureBlocks.ROOFS.get(0).getDefaultState(),2);
        expect(world,pos,false,"manual slope below a frame");
        for(int height:new int[]{2,4}){
            data.put(world,pos.up(height),null);
            world.setBlockToAir(pos.up(height));
        }
        expect(world,pos,true,"manual slope with only snow above");
        world.setBlockState(pos.up(2),Blocks.STONE.getDefaultState(),2);
        expect(world,pos,false,"stone shelter");
        world.setBlockToAir(pos.up(2));
        world.setBlockState(pos,RoofFrameBlock.state(0,1),2);
        data.put(world,pos,house);
        world.setBlockState(pos.up(8),RoofFrameBlock.state(0,1),2);
        data.put(world,pos.up(8),house);
        expect(world,pos,false,"same plan beyond the height limit");
        data.put(world,pos.up(8),null);
        data.put(world,pos,null);
        world.setBlockToAir(pos.up(8));
        world.setBlockToAir(pos.up());
        world.setBlockToAir(pos);
    }

    private static void expect(WorldServer world,BlockPos pos,boolean expected,String label) {
        int top=world.getPrecipitationHeight(pos).getY();
        boolean previous=top<=pos.getY()+8;
        RoofCell owner=world.getBlockState(pos).getBlock() instanceof RoofFrameBlock?RoofFrameBlock.cell(world,pos):null;
        for(int y=pos.getY()+1;previous&&y<top;y++){
            BlockPos at=new BlockPos(pos.getX(),y,pos.getZ());
            Block block=world.getBlockState(at).getBlock();
            if(block==Blocks.AIR||block==ArchitectureBlocks.ROOF_SNOW)continue;
            RoofCell above=owner!=null&&block instanceof RoofFrameBlock?RoofFrameBlock.cell(world,at):null;
            previous=above!=null&&owner.plan.equals(above.plan);
        }
        if(previous!=expected || SnowRuntime.exposed(world,pos)!=expected)
            throw new IllegalStateException("Roof snow exposure: "+label+" (precipitation height "+top+")");
    }
}
