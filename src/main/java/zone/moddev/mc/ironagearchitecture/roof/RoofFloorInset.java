package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import zone.moddev.mc.ironagearchitecture.ArchitectureBlocks;
import zone.moddev.mc.ironagearchitecture.block.*;
import zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench.*;

/** An explicit, queued conversion of a wall-top floor. Never runs on world load. */
public final class RoofFloorInset {
    private RoofFloorInset() {}
    private static Desk movingDesk;
    static boolean moving(World w,BlockPos at){return movingDesk!=null&&movingDesk.getWorld()==w&&movingDesk.getPos().equals(at);}

    public static final class Plan {
        public RoofPlan next;
        final Map<Long,IBlockState> sources=new LinkedHashMap<>(),targets=new HashMap<>();
        public int returned;
        public String error="";
        NBTTagCompound write(){
            NBTTagCompound n=new NBTTagCompound();n.setTag("next",next.write(new NBTTagCompound()));n.setInteger("returned",returned);
            NBTTagList list=new NBTTagList();
            for(Map.Entry<Long,IBlockState> e:sources.entrySet()){
                NBTTagCompound entry=new NBTTagCompound();entry.setLong("pos",e.getKey());
                state(entry,"source",e.getValue());state(entry,"target",targets.get(e.getKey()));list.appendTag(entry);
            }
            n.setTag("moves",list);return n;
        }
        static Plan read(NBTTagCompound n){
            Plan p=new Plan();p.next=RoofPlan.read(n.getCompoundTag("next"));p.returned=n.getInteger("returned");
            NBTTagList list=n.getTagList("moves",10);if(list.tagCount()>RoofPlan.MAX_CELLS)throw new IllegalArgumentException("Too many attic floor pieces");
            for(int i=0;i<list.tagCount();i++){NBTTagCompound entry=list.getCompoundTagAt(i);long key=entry.getLong("pos");IBlockState source=state(entry,"source");
                if(!floor(source)||p.sources.put(key,source)!=null)throw new IllegalArgumentException("Invalid attic floor move");p.targets.put(key,state(entry,"target"));}
            return p;
        }
        private static void state(NBTTagCompound n,String key,IBlockState s){n.setString(key,s.getBlock().getRegistryName().toString());n.setInteger(key+"Meta",s.getBlock().getMetaFromState(s));}
        private static IBlockState state(NBTTagCompound n,String key){Block b=Block.getBlockFromName(n.getString(key));if(b==null)throw new IllegalArgumentException("Missing attic floor material");return b.getStateFromMeta(n.getInteger(key+"Meta"));}
    }

    private static boolean floor(IBlockState s){return s.getBlock() instanceof JettyFloorBlock&&((JettyFloorBlock)s.getBlock()).shape==FloorShape.FULL;}
    static RoofPlan lower(RoofPlan p){
        RoofPlan next=p.settingsCopy();next.minX++;next.maxX--;next.minZ++;next.maxZ--;next.floorY--;
        next.seat=1;next.wallInset=1;next.revision++;
        for(RoofFeature f:next.features)if(f.y>=0)f.y--;
        return next;
    }
    private static boolean edge(RoofPlan p,BlockPos at){return at.getX()==p.minX||at.getX()==p.maxX||at.getZ()==p.minZ||at.getZ()==p.maxZ;}
    private static boolean blocked(World w,BlockPos at,IBlockState state){
        List<AxisAlignedBB> boxes=new ArrayList<>();state.getBlock().addCollisionBoxToList(state,w,at,new AxisAlignedBB(at,at.add(1,1,1)),boxes,null);
        for(AxisAlignedBB box:boxes)if(!w.checkNoEntityCollision(box))return true;return false;
    }
    public static Plan quote(Desk d,EntityPlayer player){
        Plan q=new Plan();RoofPlan p=d.drawing;World w=d.getWorld();
        if(p==null){q.error="Detect the attic floor first.";return q;}
        if(d.active||RoofConstruction.busy(w,p.id)){q.error="Finish or cancel the current roof job first.";return q;}
        if(p.version<2){q.error="Use the current roof controls before fitting this older floor.";return q;}
        if(RoofSupports.ring(w,p)){q.error="The floor already sits between the walls.";return q;}
        if(p.width()<6||p.length()<6||p.floorY<2){q.error="Leave at least a 4 x 4 floor inside the walls.";return q;}
        q.error=RoofSalvage.loaded(w,p);if(!q.error.isEmpty())return q;
        for(RoofCell c:RoofDeconstruction.owned(d).values())for(RoofWindow window:c.windows)if(window.open){q.error="Close the roof windows before fitting the floor.";return q;}
        q.next=lower(p);
        RoofPlanner.solve(q.next);if(!q.next.valid()){q.error=q.next.error;return q;}
        q.next=q.next.settingsCopy();
        for(int x=p.minX;x<=p.maxX;x++)for(int z=p.minZ;z<=p.maxZ;z++){
            BlockPos at=new BlockPos(x,p.floorY,z),below=at.down();IBlockState source=w.getBlockState(at),target=w.getBlockState(below);boolean border=edge(p,at);
            if(border&&!RoofSupports.wall(w,below)){q.error="Complete the wall course beneath the floor edges.";return q;}
            if(!floor(source)){
                if(!w.isAirBlock(at)){q.error="Clear the non-floor block at "+x+", "+p.floorY+", "+z+".";return q;}
                // A cancelled conversion can resume from pieces already moved or recovered.
                if(!border&&edge(q.next,below)&&!floor(target)){q.error="Complete the inner floor perimeter before fitting it.";return q;}
                continue;
            }
            if(w.getBlockState(at.up()).getBlock() instanceof ArchitectWorkbench&&!at.up().equals(d.getPos())){q.error="Move the other workbench off this floor first.";return q;}
            if(!border&&!w.isAirBlock(below)&&!source.equals(target)){q.error="Clear the room beneath the attic floor first.";return q;}
            ItemStack item=new ItemStack(((JettyFloorBlock)source.getBlock()).canonical());
            if(player!=null&&(!w.isBlockModifiable(player,at)||!w.isBlockModifiable(player,below)||!player.canPlayerEdit(at,EnumFacing.DOWN,item)||!player.canPlayerEdit(below,EnumFacing.UP,item))){q.error="You cannot move every floor piece in this area.";return q;}
            if(!border&&blocked(w,below,source)){q.error="Move clear of the floor below before fitting it.";return q;}
            q.sources.put(at.toLong(),source);q.targets.put(at.toLong(),target);
            if(border||!w.isAirBlock(below))q.returned++;
        }
        if(!q.sources.containsKey(d.getPos().down().toLong())){q.error="Keep the bench on an interior floor piece.";return q;}
        if(edge(p,d.getPos().down())){q.error="Move the bench off the edge of the attic floor first.";return q;}
        return q;
    }
    public static boolean start(Desk d,EntityPlayer player){
        Plan q=quote(d,player);if(!q.error.isEmpty()){d.status=q.error;return false;}
        RoofDesignConstruction.Job job=new RoofDesignConstruction.Job();job.floorInset=q;
        d.operations.clear();d.operations.addAll(q.sources.keySet());long bench=d.getPos().down().toLong();d.operations.remove(bench);d.operations.add(bench);
        d.index=0;d.remaining=0;d.prior=null;d.job=job;d.active=true;d.preview=false;d.creative=player!=null&&player.capabilities.isCreativeMode;
        d.status="Fitting the attic floor inside the walls...";d.markDirty();RoofConstruction.enqueue(d);return true;
    }
    static int work(Desk d){if(d.index>=d.operations.size())return 1;BlockPos at=BlockPos.fromLong(d.operations.get(d.index));return at.equals(d.getPos().down())?3:edge(d.drawing,at)?1:2;}
    static boolean step(Desk d){
        Plan plan=d.job.floorInset;World w=d.getWorld();
        if(d.index>=d.operations.size())throw new IllegalStateException("Missing final attic floor move");
        BlockPos at=BlockPos.fromLong(d.operations.get(d.index)),below=at.down();IBlockState source=plan.sources.get(at.toLong());boolean border=edge(d.drawing,at),last=at.equals(d.getPos().down());
        if(!w.isBlockLoaded(at)){d.status="Paused: a floor chunk is unloaded.";return false;}
        if(!source.equals(w.getBlockState(at))||!border&&!plan.targets.get(at.toLong()).equals(w.getBlockState(below))||border&&!RoofSupports.wall(w,below)){
            d.status="Paused: a floor position changed. Restore it or cancel.";return false;
        }
        if(!border&&blocked(w,below,source)){d.status="Paused: someone is beneath the new floor.";return false;}
        boolean refund=border||!w.isAirBlock(below);
        List<ItemStack> returns=refund&&!d.creative?source.getBlock().getDrops(w,at,source,0):Collections.emptyList();
        if(last){
            // Keep this same Desk object so inventory, clipboard ownership and a live job survive.
            if(w.getTileEntity(d.getPos())!=d||!(w.getBlockState(d.getPos()).getBlock() instanceof ArchitectWorkbench)){d.status="Paused: the workbench changed.";return false;}
            movingDesk=d;
            try{
                if(w.isAirBlock(below))w.setBlockState(below,source,3);
                BlockPos old=d.getPos();IBlockState bench=w.getBlockState(old);
                w.setBlockToAir(old);w.setBlockState(at,bench,3);d.setPos(at);d.validate();w.setTileEntity(at,d);
            }finally{movingDesk=null;}
            d.active=false;d.job=null;d.prior=null;d.drawing=RoofPlanner.solve(plan.next);d.automatic=false;d.operations.clear();d.index=0;
            d.status="Floor fitted. Reopen the bench and build or repair the roof.";RoofData.get(w).draft(d.drawing);
            for(EntityPlayer player:new ArrayList<>(w.playerEntities))if(player.openContainer instanceof Storage&&((Storage)player.openContainer).desk==d){player.closeScreen();player.sendStatusMessage(new TextComponentString(d.status));}
            RoofConstruction.changes+=3;
        }else{
            if(!border&&w.isAirBlock(below))w.setBlockState(below,source,3);
            w.setBlockToAir(at);d.index++;d.status="Fitting floor: "+d.index+" / "+d.operations.size()+".";RoofConstruction.changes+=border?1:2;
        }
        for(ItemStack item:returns)d.give(item);d.markDirty();return true;
    }
}
