package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.*;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import zone.moddev.mc.ironagearchitecture.SaveTiming;
import zone.moddev.mc.ironagearchitecture.block.SmartChunkWork;

/** Cell descriptors live with their chunks. Only small construction drawings use saved data. */
public final class RoofData extends WorldSavedData {
    private static final String NAME="ironagearchitecture_roof_plans_v1";
    private static final Map<World,RoofData> CLIENT=new WeakHashMap<>();
    private final Map<Chunk,RoofChunkStorage> serverCells=Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<Long,Map<Long,RoofCell>> clientCells=new ConcurrentHashMap<>();
    public final Map<UUID,RoofPlan> plans=new LinkedHashMap<>();
    private final Set<UUID> retiredClipboards=new HashSet<>(),retiredLegacyClipboardDrawings=new HashSet<>();
    public boolean clipboardRetired(UUID owner,UUID drawing){return owner!=null?retiredClipboards.contains(owner):drawing!=null&&retiredLegacyClipboardDrawings.contains(drawing);}
    public void retireClipboard(UUID owner,UUID drawing){if(owner!=null)retiredClipboards.add(owner);if(drawing!=null)retiredLegacyClipboardDrawings.add(drawing);markDirty();}
    private void readClipboardRetirements(NBTTagCompound n){for(String key:new String[]{"retiredClipboards","retiredLegacyClipboardDrawings"}){Set<UUID> ids=key.equals("retiredClipboards")?retiredClipboards:retiredLegacyClipboardDrawings;ids.clear();NBTTagList list=n.getTagList(key,10);for(int i=0;i<list.tagCount();i++)ids.add(list.getCompoundTagAt(i).getUniqueId("id"));}}
    private void writeClipboardRetirements(NBTTagCompound n){for(String key:new String[]{"retiredClipboards","retiredLegacyClipboardDrawings"}){Set<UUID> ids=key.equals("retiredClipboards")?retiredClipboards:retiredLegacyClipboardDrawings;NBTTagList list=new NBTTagList();for(UUID id:ids){NBTTagCompound item=new NBTTagCompound();item.setUniqueId("id",id);list.appendTag(item);}if(ids.isEmpty())n.removeTag(key);else n.setTag(key,list);}}
    private final Map<UUID,Set<String>> removedWindows=new HashMap<>();
    private final Map<UUID,int[]> woodRemainders=new HashMap<>();
    public int pendingTimber(UUID plan,int wood){int[] n=woodRemainders.get(plan);return n==null?0:n[wood];}
    private final Map<UUID,Set<String>> claimedTimber=new HashMap<>();
    public boolean timberClaimed(UUID plan,String unit){return claimedTimber.getOrDefault(plan,Collections.emptySet()).contains(unit);}
    public boolean claimTimber(UUID plan,String unit){boolean added=claimedTimber.computeIfAbsent(plan,k->new HashSet<>()).add(unit);if(added)markDirty();return added;}
    public void restoreTimber(UUID plan,String unit){Set<String> ids=claimedTimber.get(plan);if(ids!=null&&ids.remove(unit)){if(ids.isEmpty())claimedTimber.remove(plan);markDirty();}}
    public int refundTimber(UUID plan,int wood,int units){if(wood<0||wood>=6||units<0||units>65536)throw new IllegalArgumentException("Invalid roof timber refund");if(units==0)return 0;int[] left=woodRemainders.computeIfAbsent(plan,k->new int[6]);int total=left[wood]+units;left[wood]=total&1;markDirty();return total/2;}
    public boolean removed(UUID plan,String id){return removedWindows.getOrDefault(plan,Collections.emptySet()).contains(id);}
    public void removeWindow(UUID plan,String id){removedWindows.computeIfAbsent(plan,k->new HashSet<>()).add(id);markDirty();}
    public void restoreWindow(UUID plan,String id){Set<String> ids=removedWindows.get(plan);if(ids!=null&&ids.remove(id)){if(ids.isEmpty())removedWindows.remove(plan);markDirty();}}
    public RoofData(){super(NAME);}public RoofData(String name){super(name);}
    public static RoofData get(World w){if(w.isRemote)return CLIENT.computeIfAbsent(w,k->new RoofData());RoofData d=(RoofData)w.getPerWorldStorage().getOrLoadData(RoofData.class,NAME);if(d==null){d=new RoofData();w.getPerWorldStorage().setData(NAME,d);}return d;}
    private static long key(int x,int z){return RoofPlan.column(x,z);}
    public Map<Long,RoofCell> chunk(World world,int x,int z) {
        if (world.isRemote) return clientCells.getOrDefault(key(x,z),Collections.emptyMap());
        Chunk loaded=world.getChunkProvider().getLoadedChunk(x,z);
        RoofChunkStorage cells=loaded==null ? null : serverCells.get(loaded);
        return cells==null ? Collections.emptyMap() : cells.view;
    }
    public RoofCell at(World w,BlockPos p){return chunk(w,p.getX()>>4,p.getZ()>>4).get(p.toLong());}
    public Map<Long,RoofCell> owned(World w,RoofPlan plan){Map<Long,RoofCell> result=new TreeMap<>();for(int x=(plan.minX-6)>>4;x<=(plan.maxX+6)>>4;x++)for(int z=(plan.minZ-6)>>4;z<=(plan.maxZ+6)>>4;z++)for(Map.Entry<Long,RoofCell> e:chunk(w,x,z).entrySet())if(e.getValue().plan.equals(plan.id))result.put(e.getKey(),e.getValue());return result;}
    /** Physical parts keep the built footprint while a different drawing is being edited. */
    public RoofPlan interaction(UUID id,BlockPos at){RoofPlan built=plans.get(id);if(built!=null&&at.getX()>=built.minX-6&&at.getX()<=built.maxX+6&&at.getZ()>=built.minZ-6&&at.getZ()<=built.maxZ+6)return built;return drawing(id);}
    public RoofPlan drawing(UUID id){RoofPlan p=drafts.get(id);return p==null?plans.get(id):p;}
    public final Map<UUID,RoofPlan> drafts=new LinkedHashMap<>();
    public void draft(RoofPlan p){drafts.put(p.id,p.settingsCopy());markDirty();}
    public void put(World w,BlockPos p,RoofCell cell){
        if(!w.isBlockLoaded(p))throw new IllegalStateException("Roof chunk is unloaded");
        if(cell!=null)RoofMeshes.prepare(cell);
        if(w.isRemote) {
            Map<Long,RoofCell> map=clientCells.computeIfAbsent(key(p.getX()>>4,p.getZ()>>4),k->new ConcurrentHashMap<>());
            if(cell==null)map.remove(p.toLong());else map.put(p.toLong(),cell);
        } else {
            Chunk c=w.getChunkFromBlockCoords(p);
            serverCells.computeIfAbsent(c,k->new RoofChunkStorage()).put(p.toLong(),cell);
            c.setChunkModified();
            RoofNetwork.changed(w,p,cell);
            zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.edited(w,p);
            if(cell!=null&&!cell.windows.isEmpty())zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.clearLooseIn(w,p);
        }
    }
    public void snapshot(int x,int z,boolean replace,Map<Long,RoofCell> cells){long k=key(x,z);Map<Long,RoofCell> map=clientCells.computeIfAbsent(k,q->new ConcurrentHashMap<>());if(replace)map.clear();for(Map.Entry<Long,RoofCell> e:cells.entrySet()){if(e.getValue()==null)map.remove(e.getKey());else{RoofMeshes.prepare(e.getValue());map.put(e.getKey(),e.getValue());}}}
    public void forget(int x,int z){clientCells.remove(key(x,z));}
    public void savePlan(RoofPlan p){plans.put(p.id,p.settingsCopy());markDirty();}
    public RoofPlan find(BlockPos floor){for(RoofPlan p:plans.values())if(p.contains(floor))return RoofPlanner.solve(p.copy());return null;}
    @Override public void readFromNBT(NBTTagCompound n){readClipboardRetirements(n);plans.clear();drafts.clear();removedWindows.clear();woodRemainders.clear();claimedTimber.clear();NBTTagList claims=n.getTagList("claimedTimber",10);for(int i=0;i<claims.tagCount();i++){NBTTagCompound c=claims.getCompoundTagAt(i);String id=c.getString("id");if(id.length()>100)throw new IllegalArgumentException("Invalid roof unit");claimedTimber.computeIfAbsent(c.getUniqueId("plan"),k->new HashSet<>()).add(id);}NBTTagList credits=n.getTagList("woodRemainders",10);for(int i=0;i<credits.tagCount();i++){NBTTagCompound c=credits.getCompoundTagAt(i);int[] a=c.getIntArray("remainders");if(a.length!=6)throw new IllegalArgumentException("Invalid roof refund");for(int v:a)if(v<0||v>1)throw new IllegalArgumentException("Invalid roof refund remainder");woodRemainders.put(c.getUniqueId("plan"),a);}NBTTagList removed=n.getTagList("removedWindows",10);for(int i=0;i<removed.tagCount();i++){NBTTagCompound a=removed.getCompoundTagAt(i);removedWindows.computeIfAbsent(a.getUniqueId("plan"),k->new HashSet<>()).add(a.getString("id"));}for(boolean draft:new boolean[]{false,true}){NBTTagList list=n.getTagList(draft?"drafts":"plans",10);for(int i=0;i<list.tagCount();i++){RoofPlan p=RoofPlan.read(list.getCompoundTagAt(i));p.cells.clear();(draft?drafts:plans).put(p.id,p);}}setDirty(false);}
    @Override public NBTTagCompound writeToNBT(NBTTagCompound n){long started=SaveTiming.start();writeClipboardRetirements(n);for(boolean draft:new boolean[]{false,true}){NBTTagList list=new NBTTagList();for(RoofPlan p:(draft?drafts:plans).values()){NBTTagCompound a=p.write(new NBTTagCompound());a.removeTag("cells");list.appendTag(a);}n.setTag(draft?"drafts":"plans",list);}NBTTagList removed=new NBTTagList();for(Map.Entry<UUID,Set<String>> e:removedWindows.entrySet())for(String id:e.getValue()){NBTTagCompound a=new NBTTagCompound();a.setUniqueId("plan",e.getKey());a.setString("id",id);removed.appendTag(a);}n.setTag("removedWindows",removed);NBTTagList claims=new NBTTagList();for(Map.Entry<UUID,Set<String>> e:claimedTimber.entrySet())for(String id:e.getValue()){NBTTagCompound c=new NBTTagCompound();c.setUniqueId("plan",e.getKey());c.setString("id",id);claims.appendTag(c);}if(claims.tagCount()>0)n.setTag("claimedTimber",claims);else n.removeTag("claimedTimber");NBTTagList credits=new NBTTagList();for(Map.Entry<UUID,int[]> e:woodRemainders.entrySet()){NBTTagCompound c=new NBTTagCompound();c.setUniqueId("plan",e.getKey());c.setIntArray("remainders",e.getValue());credits.appendTag(c);}if(credits.tagCount()>0)n.setTag("woodRemainders",credits);n.setInteger("version",2);SaveTiming.finish(SaveTiming.ROOF_PLANS,started,true);return n;}
    public static final class Events {
        @SubscribeEvent public void load(ChunkDataEvent.Load e){RoofChunkStorage cells=RoofChunkStorage.load(e.getData(),e.getChunk().xPosition,e.getChunk().zPosition);if(cells!=null&&!cells.view.isEmpty())get(e.getWorld()).serverCells.put(e.getChunk(),cells);}
        @SubscribeEvent public void loaded(ChunkEvent.Load e) {
            World world=e.getWorld();
            Chunk chunk=e.getChunk();
            RoofWindowController.loaded(world,chunk.xPosition,chunk.zPosition);
            if(!(world instanceof WorldServer))return;
            RoofChunkStorage cells=get(world).serverCells.get(chunk);
            if(cells!=null && cells.needsSnapshot()){
                // Old chunks can be encoded as their neighbourhood is loaded, within the existing
                // shape budget. A save before this job still writes the current roof synchronously.
                SmartChunkWork.enqueue((WorldServer)world,chunk,"roof-save",cells::prepareSnapshot);
            }
        }
        @SubscribeEvent public void save(ChunkDataEvent.Save e) {
            long started=SaveTiming.start();
            RoofChunkStorage cells=get(e.getWorld()).serverCells.get(e.getChunk());
            boolean rebuilt=false;
            if(cells==null){
                e.getData().removeTag(RoofChunkStorage.LEGACY);
                e.getData().removeTag(RoofChunkStorage.PACKED);
            }else rebuilt=cells.save(e.getData());
            SaveTiming.finish(SaveTiming.ROOF_CHUNK,started,rebuilt);
        }
        @SubscribeEvent public void watch(ChunkWatchEvent.Watch e){World w=e.getPlayer().world;RoofNetwork.snapshot(e.getPlayer(),e.getChunk().chunkXPos,e.getChunk().chunkZPos,get(w).chunk(w,e.getChunk().chunkXPos,e.getChunk().chunkZPos));}
        @SubscribeEvent public void unwatch(ChunkWatchEvent.UnWatch e){RoofNetwork.unwatch(e.getPlayer(),e.getChunk().chunkXPos,e.getChunk().chunkZPos);}
        @SubscribeEvent public void unload(ChunkEvent.Unload e){if(e.getWorld().isRemote)get(e.getWorld()).forget(e.getChunk().xPosition,e.getChunk().zPosition);}
        @SubscribeEvent public void worldUnload(WorldEvent.Unload e){CLIENT.remove(e.getWorld());}
    }
}
