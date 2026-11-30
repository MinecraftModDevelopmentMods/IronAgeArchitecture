package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench.Desk;

/** Uses the same persisted escrow and shared time budget as construction. */
public final class RoofDeconstruction {
    private RoofDeconstruction(){}
    public static Map<Long,RoofCell> owned(Desk d){Map<Long,RoofCell> all=new TreeMap<>();if(d.drawing==null)return all;RoofData data=RoofData.get(d.getWorld());RoofPlan built=data.plans.get(d.drawing.id);if(built!=null)all.putAll(data.owned(d.getWorld(),built));all.putAll(data.owned(d.getWorld(),d.drawing));return all;}
    public static String validate(Desk d,EntityPlayer player){if(d.drawing==null)return "Detect or select the roof first.";World w=d.getWorld();if(d.active||RoofConstruction.busy(w,d.drawing.id))return "Cancel the current roof job first.";RoofPlan built=RoofData.get(w).plans.get(d.drawing.id);String error=RoofSalvage.loaded(w,built==null?d.drawing:built);if(!error.isEmpty())return error;error=RoofSalvage.loaded(w,d.drawing);if(!error.isEmpty())return error;Map<Long,RoofCell> all=owned(d);if(all.isEmpty())return "There is no constructed roof to deconstruct.";for(long key:all.keySet()){BlockPos at=BlockPos.fromLong(key);if(!RoofDesignInteraction.host(w.getBlockState(at)))return "A roof position changed. Clear it before deconstructing.";if(player!=null&&(!w.isBlockModifiable(player,at)||!player.canPlayerEdit(at,EnumFacing.UP,null)))return "You cannot deconstruct every part of this roof.";}return "";}
    public static boolean start(Desk d,EntityPlayer player){String error=validate(d,player);if(!error.isEmpty()){d.status=error;return false;}Map<Long,RoofCell> all=owned(d);RoofPlan prior=d.drawing.settingsCopy();prior.cells.putAll(all);RoofDesignConstruction.Job job=new RoofDesignConstruction.Job();job.deconstruct=true;job.removals=all.size();d.prior=prior;d.drawing=d.drawing.settingsCopy();d.drawing.cells.clear();d.operations.clear();d.operations.addAll(all.keySet());
        // Open leaves disappear before owners, so cancelling cannot strand a paid helper.
        d.operations.sort(Comparator.comparingInt(k->{RoofCell c=all.get(k);for(RoofWindow n:c.windows)if(n.owner.toLong()==k)return 1;return 0;}));d.index=0;d.remaining=0;d.creative=false;d.job=job;d.active=true;d.preview=false;d.status="Deconstructing the roof...";d.markDirty();RoofConstruction.enqueue(d);return true;}
}
