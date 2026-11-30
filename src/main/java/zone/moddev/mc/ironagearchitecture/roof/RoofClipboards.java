package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import zone.moddev.mc.ironagearchitecture.ArchitectureBlocks;
import zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench.Desk;

/** A bench supplies one tool. Retirement is a saved lookup, never a world survey. */
public final class RoofClipboards {
    private RoofClipboards(){}
    private static final ArrayDeque<java.lang.ref.WeakReference<Desk>> LOADED=new ArrayDeque<>();
    public static void loaded(Desk d){LOADED.addLast(new java.lang.ref.WeakReference<>(d));}
    public static int finishLoads(long deadline){int count=0;while(!LOADED.isEmpty()&&count<16&&System.nanoTime()<deadline){Desk d=LOADED.removeFirst().get();count++;if(d==null||d.isInvalid()||d.getWorld()==null||!d.getWorld().isBlockLoaded(d.getPos())||d.getWorld().getTileEntity(d.getPos())!=d)continue;initialize(d);}return count;}
    public static UUID owner(ItemStack stack){return stack!=null&&stack.getItem() instanceof RoofClipboardItem&&stack.hasTagCompound()&&stack.getTagCompound().hasUniqueId("bench")?stack.getTagCompound().getUniqueId("bench"):null;}
    private static RoofData registry(World w){return RoofData.get(w.getMinecraftServer().worldServerForDimension(0));}
    public static boolean valid(World w,ItemStack stack){return stack!=null&&stack.stackSize>0&&(w.isRemote||!registry(w).clipboardRetired(owner(stack),RoofClipboardItem.bound(stack)));}
    public static boolean belongs(ItemStack stack,Desk d){UUID id=owner(stack);return stack!=null&&stack.getItem() instanceof RoofClipboardItem&&(id==null||id.equals(d.clipboardOwner)||d.clipboardOwner==null&&d.getWorld()!=null&&d.getWorld().isRemote&&stack.getTagCompound().getLong("benchPos")==d.getPos().toLong()&&stack.getTagCompound().getInteger("benchDimension")==d.getWorld().provider.getDimension());}
    public static void attach(ItemStack stack,Desk d){if(stack==null||!(stack.getItem() instanceof RoofClipboardItem))return;if(d.drawing!=null)RoofClipboardItem.bind(stack,d.drawing,d.getWorld().provider.getDimension());NBTTagCompound n=stack.hasTagCompound()?stack.getTagCompound():new NBTTagCompound();n.setUniqueId("bench",d.clipboardOwner);n.setLong("benchPos",d.getPos().toLong());n.setInteger("benchDimension",d.getWorld().provider.getDimension());stack.setTagCompound(n);}
    public static void initialize(Desk d){if(d.getWorld()==null||d.getWorld().isRemote)return;boolean changed=false;if(d.clipboardOwner==null){d.clipboardOwner=UUID.randomUUID();changed=true;if(d.getStackInSlot(27)==null)d.setInventorySlotContents(27,new ItemStack(ArchitectureBlocks.ROOF_CLIPBOARD));}ItemStack board=d.getStackInSlot(27);if(board!=null&&(!d.clipboardOwner.equals(owner(board))||d.drawing!=null&&!d.drawing.id.equals(RoofClipboardItem.bound(board)))){attach(board,d);changed=true;}net.minecraft.block.state.IBlockState state=d.getWorld().getBlockState(d.getPos());if(state.getBlock() instanceof ArchitectWorkbench&&state.getValue(ArchitectWorkbench.CLIPBOARD)!=(board!=null))changed=true;if(changed)d.markDirty();}
    public static boolean take(Desk d,EntityPlayer player,EnumHand hand){initialize(d);ItemStack board=d.getStackInSlot(27);if(board==null){player.sendStatusMessage(new TextComponentString("This workbench's clipboard is already out."));return true;}if(!d.getWorld().isBlockModifiable(player,d.getPos())||!player.canPlayerEdit(d.getPos(),net.minecraft.util.EnumFacing.UP,null))return true;if(d.drawing==null)RoofConstruction.detect(d);attach(board,d);player.setHeldItem(hand,d.removeStackFromSlot(27));return true;}
    public static boolean put(Desk d,EntityPlayer player,ItemStack board,EnumHand hand){initialize(d);if(!valid(d.getWorld(),board)||!belongs(board,d)){player.sendStatusMessage(new TextComponentString("This clipboard belongs to another workbench."));return true;}if(!d.getWorld().isBlockModifiable(player,d.getPos())||!player.canPlayerEdit(d.getPos(),net.minecraft.util.EnumFacing.UP,board))return true;if(d.drawing==null)RoofConstruction.detect(d);if(d.getStackInSlot(27)!=null&&owner(board)!=null){player.sendStatusMessage(new TextComponentString("The workbench already has its clipboard."));return true;}d.setInventorySlotContents(27,board);player.setHeldItem(hand,null);d.markDirty();return true;}
    private static boolean matches(ItemStack stack,Desk d){if(stack==null||!(stack.getItem() instanceof RoofClipboardItem))return false;UUID id=owner(stack);return id!=null?id.equals(d.clipboardOwner):d.drawing!=null&&d.drawing.id.equals(RoofClipboardItem.bound(stack));}
    public static void retire(Desk d){initialize(d);registry(d.getWorld()).retireClipboard(d.clipboardOwner,d.drawing==null?null:d.drawing.id);d.removeStackFromSlot(27);for(net.minecraft.world.WorldServer world:net.minecraftforge.common.DimensionManager.getWorlds())for(net.minecraft.entity.player.EntityPlayer entity:world.playerEntities){if(!(entity instanceof EntityPlayerMP))continue;EntityPlayerMP player=(EntityPlayerMP)entity;boolean removed=false;for(int i=0;i<player.inventory.getSizeInventory();i++)if(matches(player.inventory.getStackInSlot(i),d)){player.inventory.setInventorySlotContents(i,null);removed=true;}if(removed){player.inventoryContainer.detectAndSendChanges();RoofNetwork.clipboardRemoved(player);}}}
    public static void expire(ItemStack stack,World w,Entity entity,int slot){if(w.isRemote||valid(w,stack))return;stack.stackSize=0;if(entity instanceof EntityPlayer){EntityPlayer player=(EntityPlayer)entity;for(int i=0;i<player.inventory.getSizeInventory();i++)if(player.inventory.getStackInSlot(i)==stack)player.inventory.setInventorySlotContents(i,null);}}
}
