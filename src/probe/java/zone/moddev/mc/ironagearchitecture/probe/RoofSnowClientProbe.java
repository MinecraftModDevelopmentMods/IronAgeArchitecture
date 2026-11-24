package zone.moddev.mc.ironagearchitecture.probe;

import java.util.*;
import java.util.concurrent.Future;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.*;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import zone.moddev.mc.ironagearchitecture.*;
import zone.moddev.mc.ironagearchitecture.roof.*;
import zone.moddev.mc.ironagearchitecture.weather.*;

/** The existing cottage street, actual chunk models, and one ordinary client shovel click. */
public final class RoofSnowClientProbe {
    final RoofDesignClientProbe scene=new RoofDesignClientProbe();
    final Map<String,Object> result=new LinkedHashMap<>();final List<String> shots=new ArrayList<>();
    int phase,ticks;Future<?> pending;BlockPos target,slideTarget;int coated;
    static void require(boolean ok,String text){if(!ok)throw new IllegalStateException(text);}
    boolean complete()throws Exception{if(pending==null)return true;if(!pending.isDone())return false;pending.get();pending=null;return true;}
    void next(){phase++;ticks=0;System.out.println("IAA_SNOW_CLIENT_PHASE "+phase);}
    EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    void teleport(Minecraft mc,double x,double y,double z,float yaw,float pitch){mc.gameSettings.hideGUI=true;mc.player.capabilities.allowFlying=true;mc.player.capabilities.isFlying=true;mc.player.motionX=mc.player.motionY=mc.player.motionZ=0;mc.player.setLocationAndAngles(x,y,z,yaw,pitch);mc.player.sendPlayerAbilities();pending=mc.getIntegratedServer().addScheduledTask(()->{EntityPlayerMP p=player(mc);p.capabilities.allowFlying=true;p.capabilities.isFlying=true;p.sendPlayerAbilities();p.connection.setPlayerLocation(x,y,z,yaw,pitch);});}
    void shot(Minecraft mc,String name){net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.mcDataDir,name,mc.displayWidth,mc.displayHeight,mc.getFramebuffer());shots.add(name);}
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent e){if(e.phase!=TickEvent.Phase.END||phase==99)return;try{advance();}catch(Throwable ex){ex.printStackTrace();finish(ex.toString());}}
    void advance()throws Exception{Minecraft mc=Minecraft.getMinecraft();require(++ticks<2400,"Winter client timeout phase="+phase);
        if(phase==0&&ticks>40&&mc.currentScreen instanceof GuiMainMenu){mc.gameSettings.pauseOnLostFocus=false;mc.launchIntegratedServer(System.getProperty("iaa.previewName"),System.getProperty("iaa.previewName"),new WorldSettings(137,GameType.CREATIVE,false,false,WorldType.FLAT));next();return;}
        if(phase==1&&mc.world!=null&&mc.player!=null&&ticks>50){pending=mc.getIntegratedServer().addScheduledTask(()->{scene.scene(mc);EntityPlayerMP builder=FakePlayerFactory.getMinecraft(mc.getIntegratedServer().worldServerForDimension(0));builder.capabilities.isCreativeMode=true;require(RoofConstruction.start(scene.desks[0],builder),scene.desks[0].status);});next();return;}
        if(phase==2&&complete()&&ticks>40){for(ArchitectWorkbench.Desk d:scene.desks)if(d==null||d.active)return;pending=mc.getIntegratedServer().addScheduledTask(()->scene.finishScene(mc));next();return;}
        if(phase==3&&complete()&&ticks>60){teleport(mc,5,14,-30,0,-9);next();return;}
        if(phase==4&&complete()&&ticks>80){shot(mc,"01-roofs-before-snow.png");pending=mc.getIntegratedServer().addScheduledTask(()->{WorldServer w=mc.getIntegratedServer().worldServerForDimension(0);for(int x=-4;x<=4;x++)for(int z=-2;z<=2;z++){net.minecraft.world.chunk.Chunk c=w.getChunkFromChunkCoords(x,z);Arrays.fill(c.getBiomeArray(),(byte)Biome.getIdForBiome(Biomes.ICE_PLAINS));c.setChunkModified();player(mc).connection.sendPacket(new net.minecraft.network.play.server.SPacketChunkData(c,65535));}int[] levels={2,5,9,1,0};for(int i=0;i<scene.desks.length;i++)for(long key:RoofData.get(w).owned(w,scene.desks[i].drawing).keySet()){BlockPos p=BlockPos.fromLong(key);if(levels[i]>0&&SnowRuntime.setLevel(w,p,levels[i]))coated++;}w.getWorldInfo().setRaining(true);w.getWorldInfo().setRainTime(200000);require(coated>100,"Cottages have snow-bearing surfaces");});next();return;}
        if(phase==5&&complete()&&ticks>160){shot(mc,"02-winter-street-snowfall.png");pending=mc.getIntegratedServer().addScheduledTask(()->mc.getIntegratedServer().worldServerForDimension(0).getWorldInfo().setRaining(false));next();return;}
        if(phase==6&&complete()&&ticks>100){shot(mc,"03-winter-street-clear.png");teleport(mc,4,75,-7,0,75);next();return;}
        if(phase==7&&complete()&&ticks>80){shot(mc,"03-snow-depths-overhead.png");teleport(mc,-36,10.5,-5,0,-12);next();return;}
        if(phase==8&&complete()&&ticks>80){shot(mc,"04-eaves-and-icicles.png");teleport(mc,-5,20,-7,0,12);next();return;}
        if(phase==9&&complete()&&ticks>80){shot(mc,"05-snow-at-dormers.png");pending=mc.getIntegratedServer().addScheduledTask(()->{WorldServer w=mc.getIntegratedServer().worldServerForDimension(0);EntityPlayerMP actor=player(mc);boolean windowChecked=false;for(RoofCell c:RoofData.get(w).owned(w,scene.desks[0].drawing).values())for(RoofWindow window:c.windows)if(!windowChecked){require(RoofWindowController.toggle(w,window.owner,window.id,actor),"Snowy dormer opens");require(RoofWindowController.toggle(w,window.owner,window.id,actor),"Snowy dormer closes");windowChecked=true;}require(windowChecked,"Dormer window exists");result.put("snowyWindowOperation",true);for(long key:RoofData.get(w).owned(w,scene.desks[0].drawing).keySet()){BlockPos p=BlockPos.fromLong(key);SnowRuntime.Node n=SnowRuntime.state(w).at(p);if(n==null||n.level<2||n.surface.empty())continue;double h=SnowMesh.height(n.surface,.5,.5);if(Double.isNaN(h))continue;target=p;actor.setGameType(GameType.SURVIVAL);actor.capabilities.allowFlying=true;actor.capabilities.isFlying=true;actor.sendPlayerAbilities();actor.inventory.currentItem=0;actor.inventory.setInventorySlotContents(0,new ItemStack(Items.DIAMOND_SHOVEL));actor.inventoryContainer.detectAndSendChanges();actor.connection.setPlayerLocation(p.getX()+.5,p.getY()+h+SnowMesh.depth(n.level)+2,p.getZ()+.5,0,90);break;}require(target!=null,"Shovel test target");});next();return;}
        if(phase==10&&complete()&&ticks>60){mc.player.inventory.currentItem=0;mc.playerController.updateController();RayTraceResult hit=mc.player.rayTrace(6,1);require(hit!=null&&hit.subHit==9001,"Native ray selects snow");SnowView v=SnowRuntime.view(mc.world,hit.getBlockPos());target=v.owner(hit.getBlockPos(),mc.player.getPositionEyes(1),mc.player.getPositionEyes(1).add(mc.player.getLook(1).scale(6)));require(target!=null,"Native snow owner");mc.playerController.clickBlock(hit.getBlockPos(),hit.sideHit);next();return;}
        if(phase==11&&ticks>60){WorldServer w=mc.getIntegratedServer().worldServerForDimension(0);require(SnowRuntime.state(w).at(target).level==0,"Actual shovel packet cleared server snow");require(SnowRuntime.state(mc.world).at(target).level==0,"Shovel result synchronized");require(w.getBlockState(target).getBlock() instanceof RoofFrameBlock,"Shovel left the roof intact");result.put("nativeShovel",true);shot(mc,"06-cleared-roof-snow.png");pending=mc.getIntegratedServer().addScheduledTask(()->{EntityPlayerMP actor=player(mc);actor.setGameType(GameType.CREATIVE);actor.capabilities.isFlying=true;actor.sendPlayerAbilities();actor.connection.setPlayerLocation(5,14,-30,0,-9);mc.getIntegratedServer().saveAllWorlds(false);});next();return;}
        if(phase==12&&complete()&&ticks>40){pending=mc.getIntegratedServer().addScheduledTask(()->{WorldServer w=mc.getIntegratedServer().worldServerForDimension(0);for(long key:RoofData.get(w).owned(w,scene.desks[1].drawing).keySet()){BlockPos p=BlockPos.fromLong(key);SnowRuntime.Node n=SnowRuntime.state(w).at(p);if(n==null||n.surface.empty()||p.getZ()>0)continue;int old=n.level;for(int level=9;level>=5;level--)if(SnowRuntime.setLevel(w,p,level)&&SnowRuntime.canSlide(w,p)){slideTarget=p;break;}if(slideTarget!=null)break;SnowRuntime.setLevel(w,p,old);}require(slideTarget!=null,"Front eave has a clear snow slide route");});next();return;}
        if(phase==13&&complete()&&ticks>40){teleport(mc,slideTarget.getX()+.5,10.5,-7,0,-20);next();return;}
        if(phase==14&&complete()&&ticks>80){shot(mc,"07-before-slide.png");pending=mc.getIntegratedServer().addScheduledTask(()->require(SnowRuntime.trySlide(mc.getIntegratedServer().worldServerForDimension(0),slideTarget),"Visible slide completes"));next();return;}
        if(phase==15&&complete()&&ticks>60){shot(mc,"08-after-slide.png");result.put("harmlessSlideDemo",true);teleport(mc,35,13,-18,0,-15);next();return;}
        if(phase==16&&complete()&&ticks>60){shot(mc,"09-cold-roofs-and-comparison.png");pending=mc.getIntegratedServer().addScheduledTask(()->mc.getIntegratedServer().saveAllWorlds(false));next();return;}
        if(phase==17&&complete()&&ticks>40){result.put("coatedCells",coated);result.put("snowBytes",SnowNetwork.decodedBytes);finish("");}
    }
    void finish(String error){if(phase==99)return;phase=99;Minecraft mc=Minecraft.getMinecraft();result.put("passed",error.isEmpty());result.put("error",error);result.put("screenshots",shots);result.put("runtimeSha256",System.getProperty("iaa.runtimeSha256"));try{Files.write(mc.mcDataDir.toPath().resolve("roof-snow-client.json"),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(result).getBytes(java.nio.charset.StandardCharsets.UTF_8));}catch(Exception e){throw new RuntimeException(e);}System.out.println("IAA_CLIENT_PROBE_"+(error.isEmpty()?"PASS":"FAIL")+" roofSnow");mc.shutdown();}
}
