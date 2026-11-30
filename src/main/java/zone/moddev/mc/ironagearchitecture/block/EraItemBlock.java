package zone.moddev.mc.ironagearchitecture.block;

import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.creativetab.CreativeTabs;
import zone.moddev.mc.ironagearchitecture.EraTabs;
import zone.moddev.mc.ironagearchitecture.ArchitectureBlocks;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.player.EntityPlayer;
import java.util.List;

public class EraItemBlock extends ItemBlock {
    public EraItemBlock(Block block) {super(block);}
    @Override public CreativeTabs[] getCreativeTabs() {return EraTabs.forItem(this);}
    @Override public void getSubItems(net.minecraft.item.Item item,CreativeTabs tab,List<ItemStack> items){if(ArchitectureBlocks.available(this))super.getSubItems(item,tab,items);}
    protected static void hint(List<String> tooltip,String key) {tooltip.add(net.minecraft.util.text.translation.I18n.translateToLocal("hint.ironagearchitecture."+key));}
    @Override public void addInformation(ItemStack stack,EntityPlayer player,List<String> tooltip,boolean advanced) {
        if(block instanceof zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench){hint(tooltip,"workbench.place");hint(tooltip,"workbench.materials");return;}
        if(block instanceof RoofBlock)hint(tooltip,"roof.weather");
        if (block instanceof TrimmedRoofBlock) {
            hint(tooltip, "clay." + ((TrimmedRoofBlock) block).kind.name().toLowerCase(java.util.Locale.ROOT));
            return;
        }
        if(block instanceof RoofBlock) hint(tooltip,((RoofBlock)block).isRidge()?"roof.slope":"roof.ridge");
        if (block instanceof RoofBlock && "clay_tile".equals(((RoofBlock) block).materialKey)
                && !((RoofBlock) block).isRidge()) hint(tooltip, "clay.swap");
        if(ArchitectureBlocks.COB.contains(block)) hint(tooltip,"cob");
        if(ArchitectureBlocks.STAIRS.contains(block)) hint(tooltip,"stair");
        if(ArchitectureBlocks.COB.indexOf(block)==0||ArchitectureBlocks.STAIRS.indexOf(block)==0) hint(tooltip,"wash");
    }
}
