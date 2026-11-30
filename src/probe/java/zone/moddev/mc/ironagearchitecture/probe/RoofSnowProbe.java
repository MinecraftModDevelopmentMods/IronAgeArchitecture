package zone.moddev.mc.ironagearchitecture.probe;

import java.util.*;
import java.nio.file.*;
import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.*;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.util.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import zone.moddev.mc.ironagearchitecture.*;
import zone.moddev.mc.ironagearchitecture.block.*;
import zone.moddev.mc.ironagearchitecture.roof.RoofCell;
import zone.moddev.mc.ironagearchitecture.roof.RoofData;
import zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock;
import zone.moddev.mc.ironagearchitecture.roof.RoofPart;
import zone.moddev.mc.ironagearchitecture.weather.*;

/** Packaged, real-world weather, harvesting and persistence checks. */
public final class RoofSnowProbe {
    final WorldServer world;final MinecraftServer server;final boolean reload;
    final Map<String,Object> result=new LinkedHashMap<>();final List<BlockPos> positions=new ArrayList<>();
    final BlockPos at=new BlockPos(1008,80,1008);int ticks,phase;boolean done;
    RoofSnowProbe(WorldServer w,MinecraftServer s,boolean reload){world=w;server=s;this.reload=reload;}
    public static void start(WorldServer w,MinecraftServer s,boolean reload){net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(new RoofSnowProbe(w,s,reload));}
    static void require(boolean ok,String text){if(!ok)throw new IllegalStateException("Roof snow: "+text);}
    void halo(BlockPos p){for(int x=(p.getX()-2)>>4;x<=(p.getX()+2)>>4;x++)for(int z=(p.getZ()-2)>>4;z<=(p.getZ()+2)>>4;z++)world.getChunkFromChunkCoords(x,z);}
    void biome(BlockPos p,Biome b){halo(p);byte[] biomes=world.getChunkFromBlockCoords(p).getBiomeArray();Arrays.fill(biomes,(byte)Biome.getIdForBiome(b));world.getChunkFromBlockCoords(p).setChunkModified();}
    void next(){phase++;ticks=0;}
    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e){if(done||e.phase!=TickEvent.Phase.END)return;try{if(++ticks>1600)throw new IllegalStateException("Snow probe timed out phase="+phase);advance();}catch(Throwable ex){ex.printStackTrace();finish(ex.toString());}}
    void advance()throws Exception{
        if(reload&&phase==100){if(world.getBlockState(at.up()).getBlock()==ArchitectureBlocks.ROOF_SNOW){require(SnowRuntime.state(world).at(at).level==9,"helper repair preserves depth");result.put("missingHelperRepaired",true);finish(null);}return;}
        if(phase==0){world.getChunkFromBlockCoords(at);if(reload)halo(at);if(reload){SnowRuntime.Node n=SnowRuntime.state(world).at(at);require(n!=null&&n.level==9,"saved full-depth snow restored");require(!SnowRuntime.view(world,at).pieces.isEmpty(),"saved fragments restored");require(world.getBlockState(at.up()).getBlock()==ArchitectureBlocks.ROOF_SNOW,"saved upper helper restored");require(n.surface.equals(SnowSurface.at(world,at)),"same surface after reload");result.put("saveReload",true);world.getChunkFromBlockCoords(at).getBlockStorageArray()[at.up().getY()>>4].set(at.getX()&15,at.up().getY()&15,at.getZ()&15,Blocks.AIR.getDefaultState());n.repair=true;phase=100;ticks=0;return;}
            require(Item.getItemFromBlock(ArchitectureBlocks.ROOF_SNOW)==null,"helper has no item");
            SnowChunkIndexProbe.check(world);
            result.put("snowChunkIndex",true);
            if(ArchitectureConfig.architectsWorkbench) {
                frameLighting();
                if(!ArchitectureBlocks.ROOFS.isEmpty()){
                    SnowExposureProbe.check(world,at.add(6,48,0));
                    result.put("roofExposureColumns",true);
                }
            }
            int i=0;for(RoofBlock roof:ArchitectureBlocks.ROOFS)for(EnumFacing f:EnumFacing.HORIZONTALS){BlockPos p=at.add((i%12)*3,0,(i/12)*3);world.getChunkFromBlockCoords(p);biome(p,Biomes.ICE_PLAINS);world.setBlockState(p,roof.getDefaultState().withProperty(RoofBlock.FACING,f),3);positions.add(p);i++;}
            if(positions.isEmpty()){world.setBlockState(at,ArchitectureBlocks.SMART_THATCH.getDefaultState(),3);positions.add(at);}else world.setBlockState(at,ArchitectureBlocks.ROOFS.get(0).getDefaultState(),3);
            world.getWorldInfo().setRaining(true);world.getWorldInfo().setRainTime(200000);next();return;}
        if(phase==1&&ticks>40){int tested=0;
            for(BlockPos p:positions){
                IBlockState roof=world.getBlockState(p);
                int expectedOpacity=roof.getLightOpacity();
                for(int level:new int[]{1,2,5,9}){
                    require(SnowRuntime.setLevel(world,p,level),"all roof profiles accept snow "+p+" "+level);
                    require(!SnowRuntime.view(world,p).pieces.isEmpty(),"inline snow snapshot");
                    require(roof.getLightOpacity(world,p)==expectedOpacity,"inline snow preserves roof light opacity");
                    tested++;
                }
            }
            result.put("manualProfilesAndDepths",tested);
            require(SnowRuntime.setLevel(world,at,9),"full snow");require(world.getBlockState(at.up()).getBlock()==ArchitectureBlocks.ROOF_SNOW,"upper helper placed");RayTraceResult hit=world.rayTraceBlocks(new Vec3d(at.getX()+.5,84,at.getZ()+.5),new Vec3d(at.getX()+.5,79,at.getZ()+.5));require(hit!=null&&hit.subHit==9001,"exact helper targeting");world.setBlockState(at.up(),Blocks.STONE.getDefaultState(),3);require(world.getBlockState(at.up()).getBlock()==Blocks.STONE,"placement preserves unrelated block");require(SnowRuntime.view(world,at.up()).pieces.isEmpty(),"occupied helper clipped");world.setBlockToAir(at.up());next();return;}
        if(phase==2&&ticks>60){require(SnowRuntime.setLevel(world,at,2),"thin snow for weather test");SnowRuntime.Node n=SnowRuntime.state(world).at(at);n.age=ArchitectureConfig.snowAccumulateSeconds*20-20;n.last=world.getTotalWorldTime()-20;next();return;}
        if(phase==3&&ticks>60){SnowRuntime.Node n=SnowRuntime.state(world).at(at);require(n.level==3,"snow grows through production queue");result.put("coldAccumulation",true);world.setBlockState(at.up(3),Blocks.STONE.getDefaultState(),3);n.age=ArchitectureConfig.snowAccumulateSeconds*20-20;n.last=world.getTotalWorldTime()-20;next();return;}
        if(phase==4&&ticks>60){require(SnowRuntime.state(world).at(at).level==3,"shelter stops accumulation");result.put("shelter",true);world.setBlockToAir(at.up(3));biome(at,Biomes.DESERT);SnowRuntime.Node n=SnowRuntime.state(world).at(at);n.age=ArchitectureConfig.snowMeltSeconds*20-20;n.last=world.getTotalWorldTime()-20;next();return;}
        if(phase==5&&ticks>60){require(SnowRuntime.state(world).at(at).level==2,"warm biome melts gradually");result.put("gradualThaw",true);biome(at,Biomes.ICE_PLAINS);require(SnowRuntime.setLevel(world,at,9),"restore for shovel");
            FakePlayer player=FakePlayerFactory.getMinecraft(world);if(player.connection==null)player.connection=new net.minecraft.network.NetHandlerPlayServer(server,new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND),player);player.setGameType(GameType.SURVIVAL);player.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(Items.DIAMOND_SHOVEL));player.setLocationAndAngles(at.getX()+.5,at.getY()+3,at.getZ()+3.5,180,(float)Math.toDegrees(Math.atan2(3+player.getEyeHeight()-1.5,3)));RayTraceResult hit=SnowRuntime.ray(player);require(hit!=null&&hit.subHit==9001,"shovel sees snow");Block before=world.getBlockState(at).getBlock();SnowRuntime.clear(player,hit.getBlockPos());require(SnowRuntime.state(world).at(at).level==0,"shovel clears snow");require(world.getBlockState(at).getBlock()==before,"shovel preserves roof");List<EntityItem> drops=world.getEntitiesWithinAABB(EntityItem.class,new AxisAlignedBB(at.add(-2,-1,-2),at.add(3,4,3)));int balls=0;for(EntityItem item:drops)if(item.getEntityItem().getItem()==Items.SNOWBALL)balls+=item.getEntityItem().stackSize;require(balls==8,"one vanilla depth-based snow refund");require(player.getHeldItemMainhand().getItemDamage()==1,"one shovel durability");result.put("shovelAndDrops",true);
            BlockPos slideAt=at.add(100,0,0);world.getChunkFromBlockCoords(slideAt);halo(slideAt);world.setBlockState(slideAt,ArchitectureBlocks.ROOFS.get(0).getDefaultState().withProperty(RoofBlock.FACING,EnumFacing.NORTH),3);world.setBlockState(slideAt.south().down(3),Blocks.STONE.getDefaultState(),3);require(SnowRuntime.setLevel(world,slideAt,9),"slide source");world.setBlockState(slideAt.south(),Blocks.STONE.getDefaultState(),3);require(!SnowRuntime.trySlide(world,slideAt),"blocked slide leaves snow alone");require(SnowRuntime.state(world).at(slideAt).level==9,"blocked slide preserves quantity");world.setBlockToAir(slideAt.south());require(SnowRuntime.trySlide(world,slideAt),"clear slide settles");require(world.getBlockState(slideAt.south().down(2)).getBlock()==Blocks.SNOW_LAYER&&world.getBlockState(slideAt.south().down(2)).getValue(BlockSnow.LAYERS)==8,"slide conserves eight layers");require(world.getBlockState(slideAt).getBlock() instanceof RoofBlock,"slide preserves structure");result.put("slideAndConservation",true);
            BlockPos entityAt=at.add(106,0,0);halo(entityAt);world.setBlockState(entityAt,ArchitectureBlocks.ROOFS.get(0).getDefaultState(),3);require(SnowRuntime.setLevel(world,entityAt,1),"entity test frosting");net.minecraft.entity.passive.EntityPig pig=new net.minecraft.entity.passive.EntityPig(world);pig.setPosition(entityAt.getX()+.5,entityAt.getY()+1.1,entityAt.getZ()+.5);world.spawnEntity(pig);require(!SnowRuntime.setLevel(world,entityAt,9),"growth defers around an entity");require(SnowRuntime.state(world).at(entityAt).level==1,"deferred growth rolls back");world.removeEntity(pig);require(SnowRuntime.setLevel(world,entityAt,9),"growth resumes when clear");result.put("entityClearance",true);
            for(EnumFacing facing:EnumFacing.HORIZONTALS){BlockPos smartAt=at.add(112+facing.getHorizontalIndex()*3,0,0);world.getChunkFromBlockCoords(smartAt);halo(smartAt);world.setBlockState(smartAt,ArchitectureBlocks.SMART_THATCH.getDefaultState().withProperty(SmartThatchBlock.FACING,facing),3);require(SnowRuntime.setLevel(world,smartAt,9),"smart thatch snow "+facing);require(!SnowRuntime.view(world,smartAt).pieces.isEmpty(),"smart snow view");}result.put("smartThatchFacings",4);
            BlockPos border=new BlockPos(4992,80,4992);world.getChunkFromBlockCoords(border);world.setBlockState(border,ArchitectureBlocks.ROOFS.get(0).getDefaultState(),2);int loaded=world.getChunkProvider().getLoadedChunkCount();require(!SnowSurface.available(world,border),"border fixture has missing neighbours");require(!SnowRuntime.setLevel(world,border,9),"incomplete border retains its previous profile");require(loaded==world.getChunkProvider().getLoadedChunkCount(),"weather survey never loads neighbours");result.put("noForcedChunks",true);
            SnowRuntime.setLevel(world,at,9);chunkUnloadOrder();server.saveAllWorlds(false);result.put("savedDepth",9);result.put("snowTransitions",SnowRuntime.transitions);result.put("maxWeatherWorkMs",SnowRuntime.maxWorkNanos/1e6);finish(null);}
    }
    void frameLighting(){
        BlockPos pos=at.east(2);
        int[] skin={0,32,0,32,8,24,4,0};
        UUID plan=new UUID(2,7);
        RoofData data=RoofData.get(world);
        IBlockState bare=RoofFrameBlock.state(0,0),covered=RoofFrameBlock.state(0,1);
        for (RoofCell legacy : Arrays.asList(null,new RoofCell(plan,pos,new int[0],skin))) {
            data.put(world,pos,legacy);
            require(bare.getLightOpacity(world,pos)==0 && covered.getLightOpacity(world,pos)==255,"old frames use their cover metadata for lighting");
        }
        RoofPart cover=new RoofPart("test-cover",pos,RoofPart.COVER,1,skin);
        data.put(world,pos,new RoofCell(plan,pos,Collections.singletonList(cover),Collections.emptyList()));
        require(bare.getLightOpacity(world,pos)==255,"a designed covering shades its cell");
        data.put(world,pos,new RoofCell(plan,pos,Collections.singletonList(cover.withMaterial(0)),Collections.emptyList()));
        require(covered.getLightOpacity(world,pos)==0,"an uncovered designed frame passes light");
        data.put(world,pos,null);
        int unopened=-4123;
        int loaded=world.getChunkProvider().getLoadedChunkCount();
        require(world.getChunkProvider().getLoadedChunk(unopened,unopened)==null,"lighting fixture has an unloaded chunk");
        require(data.chunk(world,unopened,unopened).isEmpty(),"unloaded chunk has no active roof descriptors");
        require(world.getChunkProvider().getLoadedChunkCount()==loaded,"roof lighting lookup never loads a chunk");
        result.put("frameLighting",true);
    }
    void chunkUnloadOrder(){
        net.minecraft.world.chunk.Chunk chunk=world.getChunkFromBlockCoords(at);
        SnowRuntime.Events events=new SnowRuntime.Events();
        net.minecraft.nbt.NBTTagCompound before=new net.minecraft.nbt.NBTTagCompound();
        events.save(new net.minecraftforge.event.world.ChunkDataEvent.Save(chunk,before));
        String tag="ironagearchitecture_roof_snow";
        require(before.getCompoundTag(tag).getIntArray("records").length>0,"ordinary chunk save contains snow");
        net.minecraft.nbt.NBTTagCompound repeated=new net.minecraft.nbt.NBTTagCompound();
        events.save(new net.minecraftforge.event.world.ChunkDataEvent.Save(chunk,repeated));
        require(before.getTag(tag)==repeated.getTag(tag),"unchanged chunks reuse their snow snapshot");
        net.minecraft.nbt.NBTTagCompound frozen=before.copy();
        require(SnowRuntime.setLevel(world,at,2),"change snow after handing a snapshot to Anvil");
        net.minecraft.nbt.NBTTagCompound edited=new net.minecraft.nbt.NBTTagCompound();
        events.save(new net.minecraftforge.event.world.ChunkDataEvent.Save(chunk,edited));
        require(!edited.equals(before)&&before.equals(frozen),"edits are saved without changing the pending IO snapshot");
        require(SnowRuntime.setLevel(world,at,9),"restore full snow before unloading");
        events.unload(new net.minecraftforge.event.world.ChunkEvent.Unload(chunk));
        net.minecraft.nbt.NBTTagCompound after=new net.minecraft.nbt.NBTTagCompound();
        events.save(new net.minecraftforge.event.world.ChunkDataEvent.Save(chunk,after));
        require(before.equals(after),"save after unload retains the complete snow snapshot");
        events.load(new net.minecraftforge.event.world.ChunkDataEvent.Load(chunk,after));
        events.loaded(new net.minecraftforge.event.world.ChunkEvent.Load(chunk));
        net.minecraft.nbt.NBTTagCompound reloaded=new net.minecraft.nbt.NBTTagCompound();
        events.save(new net.minecraftforge.event.world.ChunkDataEvent.Save(chunk,reloaded));
        require(after.getTag(tag)==reloaded.getTag(tag),"unchanged loaded snow is already encoded");
        require(SnowRuntime.state(world).at(at).level==9,"unloaded chunk restores its depth");
        require(!SnowRuntime.view(world,at.up()).pieces.isEmpty(),"unloaded chunk restores helper geometry");
        result.put("saveAfterUnload",true);
        result.put("immutableSaveSnapshots",true);
    }
    void finish(String error){done=true;result.put("roofSnowProbe",true);result.put("passed",error==null);if(error!=null)result.put("error",error);result.put("runtimeSha256",System.getProperty("iaa.runtimeSha256"));try{Files.write(Paths.get(System.getProperty("iaa.receipt")),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(result).getBytes(java.nio.charset.StandardCharsets.UTF_8));}catch(Exception ex){throw new RuntimeException(ex);}server.initiateShutdown();}
}
