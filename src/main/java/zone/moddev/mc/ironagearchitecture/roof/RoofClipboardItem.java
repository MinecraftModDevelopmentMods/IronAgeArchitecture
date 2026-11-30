package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import zone.moddev.mc.ironagearchitecture.*;

/** A reusable reference to a server-side drawing. The item never contains trusted geometry. */
public final class RoofClipboardItem extends Item {
    public RoofClipboardItem(){setMaxStackSize(1);setCreativeTab(EraTabs.tab(Era.IRON_AGE));}
    @Override public CreativeTabs[] getCreativeTabs(){return EraTabs.forItem(this);}
    @Override public void getSubItems(Item item,CreativeTabs tab,List<ItemStack> stacks){if(ArchitectureConfig.buildingMode.automatic())stacks.add(new ItemStack(item));}
    public static UUID bound(ItemStack stack){return stack!=null&&stack.getItem() instanceof RoofClipboardItem&&stack.hasTagCompound()&&stack.getTagCompound().hasUniqueId("drawing")?stack.getTagCompound().getUniqueId("drawing"):null;}
    public static void bind(ItemStack stack,RoofPlan p,int dimension){boolean same=p.id.equals(bound(stack));NBTTagCompound n=stack.hasTagCompound()?stack.getTagCompound():new NBTTagCompound();n.setUniqueId("drawing",p.id);n.setInteger("dimension",dimension);if(!same){n.setInteger("selected",-1);n.setInteger("placement",0);n.setInteger("tool",0);RoofFeature f=new RoofFeature();f.type=RoofFeature.WINDOW;f.width=1;f.wood=p.wood;n.setTag("options",f.write());}stack.setTagCompound(n);}
    @Override public void onUpdate(ItemStack stack,World w,net.minecraft.entity.Entity entity,int slot,boolean selected){RoofClipboards.expire(stack,w,entity,slot);}
    @Override public boolean onEntityItemUpdate(net.minecraft.entity.item.EntityItem entity){if(!entity.world.isRemote&&!RoofClipboards.valid(entity.world,entity.getEntityItem())){entity.setDead();return true;}return false;}
    @Override public ActionResult<ItemStack> onItemRightClick(ItemStack stack,World w,EntityPlayer player,EnumHand hand){if(!w.isRemote&&!RoofClipboards.valid(w,stack))return new ActionResult<>(EnumActionResult.FAIL,stack);if(w.isRemote){if(player.isSneaking())IronAgeArchitecture.proxy.clipboardScreen(stack);else if(!IronAgeArchitecture.proxy.clipboardPoint(stack,player)){if(stack.hasTagCompound()&&stack.getTagCompound().getInteger("placement")>0)player.sendStatusMessage(new net.minecraft.util.text.TextComponentString("Aim at the preview within six blocks. Sneak-use for settings."));else IronAgeArchitecture.proxy.clipboardScreen(stack);}}return new ActionResult<>(EnumActionResult.SUCCESS,stack);}
    @Override public EnumActionResult onItemUse(ItemStack stack,EntityPlayer player,World w,BlockPos pos,EnumHand hand,EnumFacing side,float x,float y,float z){if(w.getTileEntity(pos) instanceof ArchitectWorkbench.Desk){if(!w.isRemote)RoofClipboards.put((ArchitectWorkbench.Desk)w.getTileEntity(pos),player,stack,hand);return EnumActionResult.SUCCESS;}if(player.isSneaking()&&stack.hasTagCompound()&&stack.getTagCompound().getInteger("placement")>0){if(w.isRemote)IronAgeArchitecture.proxy.clipboardScreen(stack);return EnumActionResult.SUCCESS;}if(!w.isRemote&&RoofClipboards.valid(w,stack))RoofDrafts.point(w,player,stack,pos,side);return EnumActionResult.SUCCESS;}
    @Override public void addInformation(ItemStack stack,EntityPlayer player,List<String> lines,boolean advanced){lines.add(bound(stack)==null?"Use on an architect's workbench to link a drawing.":"Sneak-use in air to choose a roof or window tool.");lines.add("Choose placement, then right-click the preview.");lines.add("Use on its workbench to put it back.");lines.add("Removed when its workbench is broken.");lines.add("Fit roofing at the workbench after building the frame.");lines.add("Changes are built and paid for at the workbench.");}
}
