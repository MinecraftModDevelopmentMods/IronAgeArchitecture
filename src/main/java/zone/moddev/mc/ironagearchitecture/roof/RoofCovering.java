package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench.Desk;

/** Fits existing roof sections in place, without dismantling their frame. */
public final class RoofCovering {
    private RoofCovering() {}

    public static final class Quote {
        final Map<Long,RoofCell> cells=new TreeMap<>();
        final Map<String,List<Long>> units=new TreeMap<>();
        public int required,supplied;
        public String error="";
    }

    private static String legacyId(RoofCell c) { return "legacy-cover:"+c.owner.toLong(); }

    /** Index once per quotation/job; a paid sheet may have fragments in several cells. */
    static Map<String,List<Long>> index(Map<Long,RoofCell> cells) {
        Map<String,List<Long>> units=new TreeMap<>();
        for(Map.Entry<Long,RoofCell> e:cells.entrySet()) {
            RoofCell c=e.getValue();
            if(c.designed) {
                for(RoofPart p:c.parts) if(p.kind==RoofPart.COVER)
                    units.computeIfAbsent(p.id,k->new ArrayList<>()).add(e.getKey());
            } else if(c.coverable()) units.computeIfAbsent(legacyId(c),k->new ArrayList<>()).add(e.getKey());
        }
        return units;
    }

    public static Quote quote(Desk d,EntityPlayer player) {
        Quote q=new Quote();
        ItemStack material=RoofConstruction.coverItem(d.roofing);
        if(material!=null) q.supplied=d.count(material.getItem(),material.getMetadata());
        if(d.drawing==null) { q.error="Detect or select the built roof first."; return q; }
        World w=d.getWorld();
        if(d.active||RoofConstruction.busy(w,d.drawing.id)) { q.error="Finish or cancel the current roof job first."; return q; }
        if(material==null) { q.error="This roofing material is disabled."; return q; }
        RoofPlan built=RoofData.get(w).plans.get(d.drawing.id);
        q.error=RoofSalvage.loaded(w,built==null?d.drawing:built);
        if(q.error.isEmpty()) q.error=RoofSalvage.loaded(w,d.drawing);
        if(!q.error.isEmpty()) return q;
        q.cells.putAll(RoofDeconstruction.owned(d));
        Map<String,List<Long>> all=index(q.cells);
        for(Map.Entry<String,List<Long>> e:all.entrySet()) {
            boolean fitted=false;
            for(long key:e.getValue()) {
                RoofCell c=q.cells.get(key);
                if(c.designed) { for(RoofPart p:c.parts) if(p.id.equals(e.getKey())&&p.material>0) fitted=true; }
                else fitted|=RoofFrameBlock.cover(w.getBlockState(BlockPos.fromLong(key)))>0;
            }
            if(!fitted) q.units.put(e.getKey(),e.getValue());
        }
        q.required=q.units.size();
        if(q.required==0) { q.error=q.cells.isEmpty()?"Build the roof frame first.":"No bare roof sections to cover."; return q; }
        if(q.required>2048) { q.error="This roof exceeds the covering job limit."; return q; }
        Set<Long> checked=new HashSet<>();
        for(List<Long> keys:q.units.values()) {
            if(keys.size()>16) { q.error="This roof section is too large to cover at the bench."; return q; }
            for(long key:keys) if(checked.add(key)) {
                BlockPos at=BlockPos.fromLong(key);
                if(!RoofDesignInteraction.host(w.getBlockState(at))) { q.error="A roof section changed. Repair the frame first."; return q; }
                if(player!=null&&(!w.isBlockModifiable(player,at)||!player.canPlayerEdit(at,EnumFacing.UP,material))) { q.error="You cannot cover every part of this roof."; return q; }
                q.error=clearance(w,at,q.cells.get(key),null,d.roofing);
                if(!q.error.isEmpty()) return q;
            }
        }
        return q;
    }

    /** Check only the covering being added, including the swing of an open roof window. */
    private static String clearance(World w,BlockPos at,RoofCell c,String id,int material) {
        List<RoofPart> parts=new ArrayList<>();
        if(c.designed) {
            for(RoofPart p:c.parts) if(p.kind==RoofPart.COVER&&p.material==0&&(id==null||id.equals(p.id))) parts.add(p.withMaterial(material));
        } else parts.add(new RoofPart(legacyId(c),c.owner,RoofPart.COVER,material,c.skin));
        RoofCell added=new RoofCell(c.plan,c.owner,parts,Collections.emptyList());
        for(AxisAlignedBB box:RoofMeshes.get(added,0).boxes) {
            for(RoofWindow window:c.windows) if(window.open)
                for(AxisAlignedBB leaf:RoofWindowGeometry.movingBoxes(window)) if(leaf.intersectsWith(box)) return "Close the window before fitting this covering.";
            if(!w.checkNoEntityCollision(box.offset(at))) return "Move clear of the roof before fitting the covering.";
        }
        return "";
    }

    public static boolean start(Desk d,EntityPlayer player) {
        Quote q=quote(d,player);
        if(!q.error.isEmpty()) { d.status=q.error; return false; }
        boolean free=player!=null&&player.capabilities.isCreativeMode;
        if(!free&&q.supplied<q.required) { d.status="Supply the missing roofing in the material slots."; return false; }
        ItemStack material=RoofConstruction.coverItem(d.roofing);
        RoofDesignConstruction.Job job=new RoofDesignConstruction.Job();
        job.covering=d.roofing;
        job.coverUnits.addAll(q.units.keySet());
        job.coverCells.putAll(q.units);
        job.indexed=true;
        if(!free) { d.take(material.getItem(),material.getMetadata(),q.required); job.escrow.add(material,q.required); }
        d.prior=d.drawing.settingsCopy();
        d.prior.cells.putAll(q.cells);
        d.operations.clear();
        for(List<Long> keys:q.units.values()) d.operations.add(keys.get(0));
        d.index=0; d.remaining=0; d.creative=free; d.job=job; d.active=true; d.preview=false;
        d.status="Fitting roofing...";
        d.markDirty(); RoofConstruction.enqueue(d);
        return true;
    }

    static boolean step(Desk d) {
        RoofDesignConstruction.Job job=d.job;
        if(d.index>=job.coverUnits.size()) return RoofDesignConstruction.complete(d);
        if(!job.indexed) { job.coverCells.putAll(index(d.prior.cells)); job.indexed=true; }
        String id=job.coverUnits.get(d.index);
        List<Long> keys=job.coverCells.get(id);
        if(keys==null||keys.isEmpty()) throw new IllegalStateException("Missing reserved roof section");
        World w=d.getWorld();
        Map<Long,RoofCell> changes=new LinkedHashMap<>();
        for(long key:keys) {
            BlockPos at=BlockPos.fromLong(key);
            if(!w.isBlockLoaded(at)) { d.status="Paused: a roof chunk is unloaded."; return false; }
            RoofCell actual=RoofData.get(w).at(w,at);
            if(!Objects.equals(actual,d.prior.cells.get(key))||!RoofDesignInteraction.host(w.getBlockState(at))||!actual.designed&&RoofFrameBlock.cover(w.getBlockState(at))!=0) {
                d.status="Paused: a roof section changed. Cancel and review the frame."; return false;
            }
            String error=clearance(w,at,actual,id,job.covering);
            if(!error.isEmpty()) { d.status="Paused: "+error; return false; }
            if(actual.designed) {
                List<RoofPart> parts=new ArrayList<>();
                for(RoofPart p:actual.parts) parts.add(p.id.equals(id)?p.withMaterial(job.covering):p);
                changes.put(key,new RoofCell(actual.plan,actual.owner,parts,actual.windows));
            } else changes.put(key,actual);
        }
        // A whole paid unit is committed together, so cancellation cannot refund a fitted fragment.
        ItemStack material=RoofConstruction.coverItem(job.covering);
        if(!d.creative&&!job.escrow.take(material,1)) throw new IllegalStateException("Missing reserved roofing material");
        RoofConstruction.changing=true;
        try {
            for(Map.Entry<Long,RoofCell> e:changes.entrySet()) {
                BlockPos at=BlockPos.fromLong(e.getKey()); RoofCell next=e.getValue();
                if(next.designed) RoofDesignInteraction.write(w,at,next);
                else {
                    IBlockState state=w.getBlockState(at);
                    w.setBlockState(at,RoofFrameBlock.state(state.getValue(RoofFrameBlock.WOOD),job.covering),3);
                    zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.edited(w,at);
                    w.checkLight(at);
                }
                d.prior.cells.put(e.getKey(),next);
                RoofConstruction.changes++;
            }
        } finally { RoofConstruction.changing=false; }
        d.index++; d.status="Fitting roofing: "+d.index+" / "+job.coverUnits.size()+"."; d.markDirty();
        return true;
    }

    static int work(Desk d) {
        RoofDesignConstruction.Job job=d.job;
        if(job!=null&&job.floorInset!=null)return RoofFloorInset.work(d);
        if(job==null||job.covering==0||d.index>=job.coverUnits.size()) return 1;
        if(!job.indexed) { job.coverCells.putAll(index(d.prior.cells)); job.indexed=true; }
        List<Long> keys=job.coverCells.get(job.coverUnits.get(d.index));
        return keys==null?1:keys.size();
    }
}
