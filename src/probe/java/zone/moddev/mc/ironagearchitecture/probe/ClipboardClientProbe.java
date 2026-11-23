package zone.moddev.mc.ironagearchitecture.probe;

import java.util.*;
import java.util.concurrent.Future;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import zone.moddev.mc.ironagearchitecture.*;
import zone.moddev.mc.ironagearchitecture.roof.*;
import zone.moddev.mc.ironagearchitecture.client.*;

/** Native take, return, sneak pickup and server-side tool retirement. */
public final class ClipboardClientProbe {
    int phase,ticks;Future<?> pending;UUID owner;final BlockPos at=new BlockPos(2,11,3),other=new BlockPos(5,11,3);final Map<String,Object> result=new LinkedHashMap<>();final List<String> shots=new ArrayList<>();
    static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    void next(int n){phase=n;ticks=0;System.out.println("IAA_CLIPBOARD_PHASE "+n);}
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent e){if(e.phase!=TickEvent.Phase.END||phase==99)return;try{advance();}catch(Throwable ex){ex.printStackTrace();finish(ex.toString());}}
    void advance()throws Exception{Minecraft mc=Minecraft.getMinecraft();require(++ticks<900,"clipboard client timeout phase="+phase);
        if(phase==0&&ticks>40&&mc.currentScreen instanceof GuiMainMenu){mc.gameSettings.pauseOnLostFocus=false;mc.launchIntegratedServer(System.getProperty("iaa.previewName"),System.getProperty("iaa.previewName"),new WorldSettings(137,GameType.CREATIVE,false,false,WorldType.FLAT));next(1);return;}
        if(phase==1&&mc.player!=null){mc.displayGuiScreen(null);pending=mc.getIntegratedServer().addScheduledTask(()->{WorldServer w=mc.getIntegratedServer().worldServerForDimension(0);for(int x=0;x<8;x++)for(int z=0;z<6;z++)w.setBlockState(new BlockPos(x,10,z),ArchitectureBlocks.findFloor("spruce",zone.moddev.mc.ironagearchitecture.block.FloorShape.FULL,null).getDefaultState(),2);for(BlockPos p:new BlockPos[]{at,other}){w.setBlockState(p,ArchitectureBlocks.ARCHITECTS_WORKBENCH.getDefaultState(),3);RoofClipboards.initialize((ArchitectWorkbench.Desk)w.getTileEntity(p));}owner=((ArchitectWorkbench.Desk)w.getTileEntity(at)).clipboardOwner;EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());player.inventory.clear();player.capabilities.allowFlying=true;player.capabilities.isFlying=true;player.sendPlayerAbilities();player.connection.setPlayerLocation(2.5,11,1,0,20);w.setWorldTime(6000);w.getGameRules().setOrCreateGameRule("doDaylightCycle","false");w.getGameRules().setOrCreateGameRule("doMobSpawning","false");});next(2);return;}
        if(phase==2&&ticks>50&&pending.isDone()){pending.get();mc.player.capabilities.isFlying=true;mc.player.sendPlayerAbilities();select(mc,4);capture(mc,"01-ready-on-bench.png");useBench(mc);next(3);return;}
        if(phase==3&&ticks>25&&mc.currentScreen instanceof WorkbenchClient.Screen&&mc.player.openContainer.getSlot(27).getHasStack()){for(java.lang.reflect.Field f:GuiScreen.class.getDeclaredFields())if(List.class.isAssignableFrom(f.getType())){f.setAccessible(true);Object value=f.get(mc.currentScreen);if(value instanceof List)for(Object b:(List<?>)value)if(b instanceof GuiButton)require(((GuiButton)b).id!=25,"no Make clipboard button");}capture(mc,"02-ready-tool-slot.png");mc.playerController.windowClick(mc.player.openContainer.windowId,27,0,ClickType.QUICK_MOVE,mc.player);next(4);return;}
        if(phase==4&&ticks>25){int slot=toolSlot(mc);require(slot>=0,"ready clipboard picked up through container");select(mc,slot);mc.player.closeScreen();ItemStack board=mc.player.getHeldItemMainhand();board.getItem().onItemRightClick(board,mc.world,mc.player,EnumHand.MAIN_HAND);next(5);return;}
        if(phase==5&&ticks>25&&mc.currentScreen instanceof RoofClipboardScreen&&WorkbenchClient.latest!=null&&WorkbenchClient.latest.clipboard&&WorkbenchClient.latest.plan!=null){capture(mc,"03-borrowed-clipboard-controls.png");mc.player.closeScreen();useBench(mc);next(6);return;}
        if(phase==6&&ticks>25){require(toolSlot(mc)<0&&mc.world.getBlockState(at).getValue(ArchitectWorkbench.CLIPBOARD),"using clipboard puts it back on bench");capture(mc,"04-returned-to-bench.png");mc.player.setSneaking(true);mc.player.connection.sendPacket(new CPacketEntityAction(mc.player,CPacketEntityAction.Action.START_SNEAKING));next(7);return;}
        if(phase==7&&ticks>8){useBench(mc);next(8);return;}
        if(phase==8&&ticks>25){require(toolSlot(mc)>=0&&!mc.world.getBlockState(at).getValue(ArchitectWorkbench.CLIPBOARD),"empty-hand sneak use borrows clipboard");mc.player.setSneaking(false);mc.player.connection.sendPacket(new CPacketEntityAction(mc.player,CPacketEntityAction.Action.STOP_SNEAKING));mc.playerController.clickBlock(at,EnumFacing.UP);next(9);return;}
        if(phase==9&&ticks>35){require(mc.world.isAirBlock(at)&&toolSlot(mc)<0,"breaking bench removes borrowed clipboard on native client");require(mc.world.getBlockState(other).getValue(ArchitectWorkbench.CLIPBOARD),"other bench keeps its clipboard");capture(mc,"05-after-bench-removal.png");result.put("readyOnBench",true);result.put("noMakeButton",true);result.put("slotPickupAndToolGui",true);result.put("returnAndSneakPickup",true);result.put("borrowedToolRemovedByBreak",true);result.put("otherBenchUnchanged",true);finish("");}
    }
    int toolSlot(Minecraft mc){for(int i=0;i<9;i++)if(owner.equals(RoofClipboards.owner(mc.player.inventory.getStackInSlot(i))))return i;return -1;}
    void select(Minecraft mc,int slot){mc.player.inventory.currentItem=slot;mc.player.connection.sendPacket(new CPacketHeldItemChange(slot));mc.playerController.updateController();}
    void useBench(Minecraft mc){mc.playerController.processRightClickBlock(mc.player,mc.world,mc.player.getHeldItemMainhand(),at,EnumFacing.UP,new Vec3d(at).addVector(.5,1,.5),EnumHand.MAIN_HAND);}
    void capture(Minecraft mc,String name){net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.mcDataDir,name,mc.displayWidth,mc.displayHeight,mc.getFramebuffer());shots.add(name);}
    void finish(String error){if(phase==99)return;Minecraft mc=Minecraft.getMinecraft();result.put("phase",phase);phase=99;result.put("passed",error.isEmpty());result.put("error",error);result.put("screenshots",shots);result.put("runtimeSha256",System.getProperty("iaa.runtimeSha256"));try{Files.write(mc.mcDataDir.toPath().resolve("clipboard-client.json"),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(result).getBytes(java.nio.charset.StandardCharsets.UTF_8));}catch(Exception e){throw new RuntimeException(e);}System.out.println("IAA_CLIENT_PROBE_"+(error.isEmpty()?"PASS":"FAIL")+" benchClipboard");mc.shutdown();}
}
