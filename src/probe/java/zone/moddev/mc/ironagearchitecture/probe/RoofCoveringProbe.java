package zone.moddev.mc.ironagearchitecture.probe;

import java.util.*;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import zone.moddev.mc.ironagearchitecture.*;
import zone.moddev.mc.ironagearchitecture.roof.*;
import zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench.Desk;

/** Survival checks in a disposable world, including a paid sheet crossing a chunk border. */
final class RoofCoveringProbe {
    private static void require(boolean ok,String message) { if(!ok) throw new IllegalStateException(message); }
    static void check(WorldServer w,EntityPlayer player) {
        for(int material=1;material<=3;material++) for(boolean legacy:new boolean[]{false,true}) check(w,player,material,legacy);
        for(int type:new int[]{RoofFeature.GABLE,RoofFeature.SHED}) dormantCovering(w,player,type);
        legacyMainCover(w,player);
    }

    private static void finish(Desk d) {
        for(int step=0;d.active&&step<4096;step++)require(RoofDesignConstruction.step(d),d.status);
        require(!d.active,"roof job finishes");
    }

    private static void buildBare(Desk d,EntityPlayer player) {
        RoofDesignConstruction.Quote q=RoofDesignConstruction.quote(d,d.drawing,player);
        require(q.error.isEmpty(),q.error);
        for(ItemStack item:q.additions.list()){
            for(int material=1;material<=3;material++)require(!item.isItemEqual(RoofConstruction.coverItem(material)),"frame bill contains no roofing");
            int needed=Math.max(0,item.stackSize-d.count(item.getItem(),item.getMetadata()));
            if(needed>0){ItemStack supply=item.copy();supply.stackSize=needed;d.give(supply);}
        }
        require(RoofConstruction.start(d,player),d.status);finish(d);
        boolean dormer=false;
        for(RoofCell c:RoofDeconstruction.owned(d).values())for(RoofPart part:c.parts)if(part.kind==RoofPart.COVER){
            require(part.material==0,"rebuilt main and dormer sections remain bare");dormer|=part.id.startsWith("feature:");
        }
        require(dormer,"dormer covering footprints retained");
    }

    private static void dormantCovering(WorldServer w,EntityPlayer player,int type) {
        Desk d=WorkbenchProbe.floor(w,1700,1700+type*32,12,14,0);
        RoofConstruction.detect(d);RoofPlan p=d.drawing;
        RoofFeature f=new RoofFeature();f.id=1;f.type=type;f.u=p.minX+1;f.v=p.minZ+4;f.cover=type==RoofFeature.GABLE?1:3;p.features.add(f);
        // A saved drawing from before the frame-first change still carries its old choice.
        d.drawing=RoofPlanner.solve(RoofPlan.read(p.write(new NBTTagCompound())));
        require(d.drawing.valid(),d.drawing.error);
        for(int x=(p.minX-6)>>4;x<=(p.maxX+6)>>4;x++)for(int z=(p.minZ-6)>>4;z<=(p.maxZ+6)>>4;z++)w.getChunkFromChunkCoords(x,z);
        buildBare(d,player);
        d.roofing=type==RoofFeature.GABLE?3:1;
        RoofCovering.Quote covering=RoofCovering.quote(d,player);require(covering.error.isEmpty(),covering.error);
        int cost=covering.required;ItemStack material=RoofConstruction.coverItem(d.roofing),supply=material.copy();supply.stackSize=cost;d.give(supply);
        require(RoofCovering.start(d,player),d.status);finish(d);
        require(d.count(material.getItem(),0)==0,"covering consumes the exact quoted supply");
        RoofDesignConstruction.Quote repair=RoofDesignConstruction.quote(d,d.drawing,player);require(repair.error.isEmpty(),repair.error);
        for(RoofCell c:repair.next.cells.values())for(RoofPart part:c.parts)if(part.kind==RoofPart.COVER)require(part.material==d.roofing,"repair preserves fitted main and dormer covering");
        require(RoofDeconstruction.start(d,player),d.status);finish(d);
        require(d.count(material.getItem(),0)==cost,"deconstruction recovers all main and dormer roofing");
        buildBare(d,player);
        require(d.count(material.getItem(),0)==cost,"rebuilding the frame does not spend recovered roofing");
    }

    private static void legacyMainCover(WorldServer w,EntityPlayer player) {
        Desk d=WorkbenchProbe.floor(w,1760,1760,12,14,0);RoofConstruction.detect(d);
        RoofPlan old=d.drawing.copy();old.version=1;RoofPlanner.solve(old);require(old.valid(),old.error);
        for(int x=(old.minX-6)>>4;x<=(old.maxX+6)>>4;x++)for(int z=(old.minZ-6)>>4;z<=(old.maxZ+6)>>4;z++)w.getChunkFromChunkCoords(x,z);
        RoofConstruction.changing=true;
        try{for(Map.Entry<Long,RoofCell> e:old.cells.entrySet()){BlockPos at=BlockPos.fromLong(e.getKey());RoofData.get(w).put(w,at,e.getValue());w.setBlockState(at,RoofFrameBlock.state(0,e.getValue().coverable()?3:0),3);}}
        finally{RoofConstruction.changing=false;}
        RoofData.get(w).savePlan(old);d.drawing=old.settingsCopy();d.drawing.version=2;
        RoofFeature f=new RoofFeature();f.id=1;f.type=RoofFeature.GABLE;f.u=old.minX+1;f.v=old.minZ+4;d.drawing.features.add(f);
        RoofDesignConstruction.Quote q=RoofDesignConstruction.quote(d,d.drawing,player);require(q.error.isEmpty(),q.error);
        int main=0,dormer=0;
        for(RoofCell c:q.next.cells.values())for(RoofPart part:c.parts)if(part.kind==RoofPart.COVER){
            if(part.id.startsWith("feature:")){dormer++;require(part.material==0,"legacy main covering cannot supply a new dormer");}
            else if(part.material==3)main++;
        }
        require(main>0&&dormer>0,"legacy upgrade exercises existing main covering and new dormer sections");
    }

    private static void check(WorldServer w,EntityPlayer player,int material,boolean legacy) {
        int z=1300+32*(material*2+(legacy?1:0)); BlockPos a=new BlockPos(1471,90,z),b=a.east(),c=b.east();
        RoofPlan p=new RoofPlan();p.version=legacy?1:2;p.minX=1470;p.maxX=1474;p.minZ=z;p.maxZ=z+2;p.floorY=85;
        for(int x=1464;x<=1480;x+=4) for(int zz=z-8;zz<=z+10;zz+=4) w.getChunkFromBlockCoords(new BlockPos(x,85,zz));
        BlockPos bench=new BlockPos(1470,86,z+1);w.setBlockState(bench,ArchitectureBlocks.ARCHITECTS_WORKBENCH.getDefaultState(),3);
        Desk d=(Desk)w.getTileEntity(bench);d.drawing=p;d.roofing=material;
        int[] skin={0,32,0,32,16,16,8,0};
        RoofPart beam=new RoofPart("beam",a,RoofPart.TIMBER,0,new int[]{0,32,0,4,8,8,4,0});
        RoofPart sheet=new RoofPart("cover:a",a,RoofPart.COVER,0,skin),other=new RoofPart("cover:b",c,RoofPart.COVER,0,skin);
        RoofPart fitted=new RoofPart("existing",a,RoofPart.COVER,3,new int[]{0,32,0,32,28,28,4,0});
        Map<Long,RoofCell> cells=new TreeMap<>();
        cells.put(a.toLong(),legacy?new RoofCell(p.id,a,beam.data,skin):new RoofCell(p.id,a,Arrays.asList(beam,sheet,fitted),Collections.emptyList()));
        cells.put(b.toLong(),legacy?new RoofCell(p.id,a,new int[0],skin):new RoofCell(p.id,b,Collections.singletonList(sheet),Collections.emptyList()));
        cells.put(c.toLong(),legacy?new RoofCell(p.id,c,new int[0],skin):new RoofCell(p.id,c,Collections.singletonList(other),Collections.emptyList()));
        RoofConstruction.changing=true;
        try { for(Map.Entry<Long,RoofCell> e:cells.entrySet()) { BlockPos at=BlockPos.fromLong(e.getKey());RoofData.get(w).put(w,at,e.getValue());w.setBlockState(at,RoofFrameBlock.state(0,0),3); } }
        finally { RoofConstruction.changing=false; }
        RoofData.get(w).savePlan(p);
        require(RoofCovering.quote(d,player).required==2,"covering counts paid units, not fragments");
        require(!RoofCovering.start(d,player)&&!d.active,"missing material does not start a job");
        ItemStack supply=RoofConstruction.coverItem(material);supply.stackSize=2;d.give(supply.copy());
        EntityPig obstruction=new EntityPig(w);obstruction.setPosition(a.getX()+.5,a.getY()+.25,a.getZ()+.5);w.spawnEntity(obstruction);
        require(!RoofCovering.quote(d,player).error.isEmpty(),"covering quote checks entity clearance");
        obstruction.setDead();w.removeEntity(obstruction);
        require(RoofCovering.start(d,player),d.status);
        require(d.count(supply.getItem(),0)==0&&d.job.escrow.units()==2,"exact material reservation");
        require(RoofDesignConstruction.step(d),"first covering section progresses");
        require(d.index==1&&d.job.escrow.units()==1,"one paid section consumed");
        for(BlockPos at:new BlockPos[]{a,b}) {
            RoofCell actual=RoofData.get(w).at(w,at);
            require(legacy?RoofFrameBlock.cover(w.getBlockState(at))==material:actual.parts.stream().anyMatch(part->part.id.equals("cover:a")&&part.material==material),"all fragments fitted atomically");
        }
        if(!legacy) {
            RoofCell actual=RoofData.get(w).at(w,a);
            require(actual.parts.contains(beam)&&actual.parts.contains(fitted),"existing timber and fitted roofing unchanged");
        }
        EntityPig delayed=new EntityPig(w);delayed.setPosition(c.getX()+.5,c.getY()+.25,c.getZ()+.5);w.spawnEntity(delayed);
        require(!RoofDesignConstruction.step(d)&&d.index==1&&d.job.escrow.units()==1,"blocked queued fitting pauses without spending material");
        delayed.setDead();w.removeEntity(delayed);
        NBTTagCompound saved=d.writeToNBT(new NBTTagCompound());d.invalidate();
        Desk resumed=new Desk();resumed.readFromNBT(saved);w.setTileEntity(bench,resumed);d=resumed;
        require(d.roofing==material&&d.index==1&&d.job.escrow.units()==1,"covering job reload retains escrow and progress");
        RoofConstruction.cancel(d);
        require(d.count(supply.getItem(),0)==1,"cancel returns only unused material");
        require(RoofCovering.quote(d,player).required==1,"restart skips fitted sections");
        require(RoofCovering.start(d,player),d.status);
        while(d.active) require(RoofDesignConstruction.step(d),d.status);
        require(d.count(supply.getItem(),0)==0&&RoofCovering.quote(d,player).required==0,"remaining material fitted exactly once");
        require(!RoofCovering.start(d,player),"completed covering cannot charge again");
        if(!legacy) {
            RoofCell actual=RoofData.get(w).at(w,a);
            RoofPart first=actual.parts.stream().filter(part->part.id.equals("cover:a")).findFirst().get();
            require(RoofDesignInteraction.change(w,actual,first,first.withMaterial(0),player),"table covering remains removable by hand");
            require(RoofCovering.quote(d,player).required==1,"stripped paid section can be refitted");
            player.capabilities.isCreativeMode=true;
            require(RoofCovering.start(d,player),"creative covering needs no inventory");
            while(d.active) require(RoofDesignConstruction.step(d),d.status);
            player.capabilities.isCreativeMode=false;
        }
        require(RoofDeconstruction.start(d,player),d.status);
        while(d.active) require(RoofDesignConstruction.step(d),d.status);
        require(d.count(supply.getItem(),0)==2+(material==3&&!legacy?1:0),"deconstruction recovers each covering item once");
        if(!legacy&&material!=3) require(d.count(RoofConstruction.coverItem(3).getItem(),0)==1,"pre-existing clay covering also recovers once");
    }
}
