package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import zone.moddev.mc.ironagearchitecture.SaveTiming;
import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.*;
import net.minecraft.init.*;
import net.minecraft.item.*;
import net.minecraft.nbt.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.*;
import net.minecraftforge.fml.common.eventhandler.*;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import zone.moddev.mc.ironagearchitecture.*;
import zone.moddev.mc.ironagearchitecture.block.*;
import zone.moddev.mc.ironagearchitecture.roof.RoofCell;
import zone.moddev.mc.ironagearchitecture.roof.RoofData;
import zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock;

/** Sparse chunk state and one fair, bounded weather queue for the whole server. */
public final class SnowRuntime {
    private static final String TAG="ironagearchitecture_roof_snow";
    private static final Map<World,State> STATES=Collections.synchronizedMap(new WeakHashMap<World,State>());
    private static final ArrayDeque<Section> WORK=new ArrayDeque<>();
    // Forge may serialize a chunk after firing its unload event. The weak key
    // keeps that final write intact without retaining the chunk or its world.
    private static final Map<Chunk,NBTTagCompound> RETIRED=new WeakHashMap<>();
    private static int changing;
    public static long lastWorkNanos,maxWorkNanos,assessments,transitions,slides;
    public static final class Node {
        public final BlockPos pos;public int level,mask,edges,age,drop;public boolean dirty,ineligible,repair;private boolean removed;public long last,meltUntil;public SnowSurface surface=SnowSurface.EMPTY;
        public Node(BlockPos p){pos=p.toImmutable();}
        public static Node read(NBTTagCompound n){Node a=new Node(BlockPos.fromLong(n.getLong("pos")));a.level=n.getByte("level");a.mask=n.getByte("mask");a.edges=n.getByte("edges");a.drop=n.getByte("drop");a.age=n.getInteger("age");if(a.pos.getY()<0||a.pos.getY()>255||a.level<0||a.level>9||a.mask<0||a.mask>7||a.edges<0||a.edges>15||a.drop<0||a.drop>24||a.age<0||a.age>2400000)throw new IllegalArgumentException("Invalid roof snow state");a.surface=SnowSurface.shared(n.getIntArray("surface"));return a;}
    }
    public static final class State {
        // Keep the packed X/Z keys and their insertion order without Long.hashCode's diagonal collisions.
        public final Map<Long,Section> chunks=new Long2ObjectLinkedOpenHashMap<>();
        public long latestMeltUntil,nextSlide;
        public final Map<Long,SnowView> views=new ConcurrentHashMap<>();
        public Node at(BlockPos p){Section c=chunks.get(chunkKey(p.getX()>>4,p.getZ()>>4));return c==null?null:c.nodes.get(p.toLong());}
    }
    private static final class Section {
        final World world;final int x,z;final BlockPos corner;final BlockPos.MutableBlockPos scanAt=new BlockPos.MutableBlockPos();final LinkedHashMap<Long,Node> nodes=new LinkedHashMap<>();
        final ArrayDeque<Node> weatherOrder=new ArrayDeque<>();
        final Long key;
        long lastViewPos;SnowView lastView;
        // Once handed to Anvil, a snapshot can still be in use by its IO thread.
        // Invalidate by dropping the reference; never edit a published tag.
        NBTTagCompound saved;
        boolean savedAgesDirty;
        int scan;boolean indexed,queued;
        Section(World w,int x,int z){world=w;this.x=x;this.z=z;key=chunkKey(x,z);corner=new BlockPos(x*16,64,z*16);}
    }
    private SnowRuntime(){}
    public static State state(World w){return STATES.computeIfAbsent(w,k->new State());}
    public static long chunkKey(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    private static Section section(World w,BlockPos p){return state(w).chunks.get(chunkKey(p.getX()>>4,p.getZ()>>4));}
    public static SnowView view(World w,BlockPos p){
        State state=w==null?null:STATES.get(w);
        if(state==null)return SnowView.EMPTY;
        long key=p.toLong();
        if(w.isRemote)return state.views.getOrDefault(key,SnowView.EMPTY);
        Section section=state.chunks.get(chunkKey(p.getX()>>4,p.getZ()>>4));
        if(section==null||section.nodes.isEmpty())return SnowView.EMPTY;
        if(section.lastView!=null&&section.lastViewPos==key)return section.lastView;
        SnowView result=SnowView.EMPTY;
        for(int dy=-1;dy<=1;dy++){
            Node owner=fragmentOwner(section,p,dy);
            if(owner!=null)result=result.with(new SnowView.Piece(owner.pos,owner.surface,owner.level,dy,owner.edges,owner.drop));
        }
        section.lastViewPos=key;
        section.lastView=result;
        return result;
    }
    // Snow extends vertically, so a helper's three possible owners are always in the same chunk.
    private static Node fragmentOwner(Section s,BlockPos cell,int dy){
        int y=cell.getY()-dy;
        if(y<0||y>255)return null;
        Node owner=s.nodes.get(cell.up(-dy).toLong());
        return owner!=null&&owner.level>0&&(owner.mask&(1<<(dy+1)))!=0?owner:null;
    }
    private static boolean occupied(Section s,BlockPos cell){
        return fragmentOwner(s,cell,0)!=null||fragmentOwner(s,cell,1)!=null||fragmentOwner(s,cell,-1)!=null;
    }
    private static Node node(Section s,BlockPos pos){long key=pos.toLong();Node n=s.nodes.get(key);if(n==null){n=new Node(pos);s.nodes.put(key,n);s.weatherOrder.add(n);s.saved=null;}return n;}
    private static void queue(Section s){if(!s.queued&&!s.world.isRemote){s.queued=true;WORK.add(s);}}
    public static void edited(World w,BlockPos pos){if(w.isRemote||changing>0)return;Section s=section(w,pos);if(s==null)return;if(w.isBlockLoaded(pos)&&SnowSurface.candidate(w.getBlockState(pos))&&!s.nodes.containsKey(pos.toLong())){node(s,pos);}Node n=s.nodes.get(pos.toLong());if(n!=null){n.dirty=true;n.ineligible=false;if(n.level>0&&SnowSurface.available(w,pos)&&!SnowSurface.at(w,pos).equals(n.surface)){n.level=0;n.age=0;n.last=w.getTotalWorldTime();publish(s,n,true);}}queue(s);}
    public static void remove(World w,BlockPos p){if(w.isRemote||changing>0)return;Section s=section(w,p);if(s==null)return;Node n=s.nodes.remove(p.toLong());if(n!=null){n.removed=true;if(s.nodes.isEmpty())s.weatherOrder.clear();n.level=0;publish(s,n,true);}}
    public static void obstructed(World w,BlockPos p){
        if(w.isRemote||changing>0)return;
        // Forge installs the new block before calling the helper's breakBlock. Its world
        // listener can be skipped in an unticked chunk, while neighbors only see the old snow.
        IBlockState helper=ArchitectureBlocks.ROOF_SNOW.getDefaultState(),replacement=w.getBlockState(p);
        SmartCobEvents.changed(w,p,helper,replacement);
        SmartWallEvents.changed(w,p,helper,replacement);
        for(SnowView.Piece piece:view(w,p).pieces){
            Node n=state(w).at(piece.owner);
            if(n!=null){n.level=0;n.age=0;publish(section(w,n.pos),n,true);}
        }
    }
    public static double volume(Node n){double v=0;for(int dy=0;dy<=1;dy++)if((n.mask&(1<<(dy+1)))!=0)v+=SnowMesh.get(n.surface,n.level,dy,0).volume();return Math.min(1,v);}
    private static boolean permitted(World w,BlockPos p,BlockPos owner){
        if(p.getY()<0||p.getY()>255||!w.isBlockLoaded(p))return false;IBlockState state=w.getBlockState(p);
        if(state.getBlock()==Blocks.AIR||state.getBlock()==ArchitectureBlocks.ROOF_SNOW||p.equals(owner))return true;
        if(state.getBlock() instanceof SmartThatchBlock&&((SmartThatchBlock)state.getBlock()).helper)return owner.equals(SmartThatchBlock.parent(w,p));
        if(state.getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock){zone.moddev.mc.ironagearchitecture.roof.RoofCell c=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,p),own=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,owner);return c!=null&&own!=null&&c.plan.equals(own.plan)&&c.windows.isEmpty();}
        return false;
    }
    // Only the client retains per-cell immutable views for the chunk mesh workers.
    private static void assemble(World w,Node n){
        State state=state(w);
        state.latestMeltUntil=Math.max(state.latestMeltUntil,n.meltUntil);
        for(int dy=-1;dy<=1;dy++){
            long key=n.pos.up(dy).toLong();
            SnowView old=state.views.getOrDefault(key,SnowView.EMPTY);
            SnowView.Piece piece=n.level>0&&(n.mask&(1<<(dy+1)))!=0
                    ?new SnowView.Piece(n.pos,n.surface,n.level,dy,n.edges,n.drop):null;
            SnowView updated=old.replace(n.pos,piece);
            if(old==updated)continue;
            if(updated==SnowView.EMPTY)state.views.remove(key);
            else state.views.put(key,updated);
        }
    }
    private static void helpers(Section section,Node n){World w=section.world;changing++;try{for(int dy=-1;dy<=1;dy++){BlockPos p=n.pos.add(0,dy,0);if(!w.isBlockLoaded(p)||p.getY()<0||p.getY()>255)continue;IBlockState block=w.getBlockState(p);boolean occupied=occupied(section,p);if(occupied&&block.getBlock()==Blocks.AIR)w.setBlockState(p,ArchitectureBlocks.ROOF_SNOW.getDefaultState(),2);else if(!occupied&&block.getBlock()==ArchitectureBlocks.ROOF_SNOW)w.setBlockState(p,Blocks.AIR.getDefaultState(),2);}}finally{changing--;}}
    private static void publish(Section s,Node n,boolean immediate){s.saved=null;s.lastView=null;State state=state(s.world);state.latestMeltUntil=Math.max(state.latestMeltUntil,n.meltUntil);helpers(s,n);if(s.world.isBlockLoaded(n.pos))s.world.getChunkFromBlockCoords(n.pos).setChunkModified();SnowNetwork.dirty(s.world,n,immediate);transitions++;}
    static boolean exposed(World world,BlockPos pos){
        int top=world.getPrecipitationHeight(pos).getY();
        if(top>pos.getY()+8)return false;
        if(top<=pos.getY()+1)return true;

        Map<Long,RoofCell> frames=null;
        RoofCell owner=null;
        BlockPos.MutableBlockPos at=new BlockPos.MutableBlockPos();
        for(int y=pos.getY()+1;y<top;y++){
            at.setPos(pos.getX(),y,pos.getZ());
            Block block=world.getBlockState(at).getBlock();
            if(block==Blocks.AIR||block==ArchitectureBlocks.ROOF_SNOW)continue;
            if(!(block instanceof RoofFrameBlock))return false;
            // Only an overhead frame needs its plan checked. Every frame in the column shares a chunk.
            if(frames==null){
                if(!(world.getBlockState(pos).getBlock() instanceof RoofFrameBlock))return false;
                frames=RoofData.get(world).chunk(world,pos.getX()>>4,pos.getZ()>>4);
                owner=frames.get(pos.toLong());
                if(owner==null)return false;
            }
            RoofCell above=frames.get(at.toLong());
            if(above==null||!owner.plan.equals(above.plan))return false;
        }
        return true;
    }
    public static boolean cold(World w,BlockPos p){return w.canSnowAt(p,false);}
    private static int edges(World w,Node n){if(!ArchitectureConfig.roofIcicles)return 0;int mask=0;for(EnumFacing f:EnumFacing.HORIZONTALS){BlockPos next=n.pos.offset(f);if(w.isBlockLoaded(next)&&w.isAirBlock(next)&&w.isAirBlock(next.down()))mask|=1<<f.getHorizontalIndex();}return mask;}
    private static int edgeDrop(World w,BlockPos pos,SnowSurface surface){
        IBlockState block=w.getBlockState(pos);if(SmartThatchBlock.owner(block))return 16;if(block.getBlock() instanceof FasciaBlock)return 6;
        if(!(block.getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock))return 0;
        int depth=0;double board=Double.POSITIVE_INFINITY,edge=Double.POSITIVE_INFINITY;for(EnumFacing side:EnumFacing.HORIZONTALS){double h=SnowMesh.edgeHeight(surface,side);if(!Double.isNaN(h))edge=Math.min(edge,h);}
        for(int dy=0;dy>=-1;dy--){zone.moddev.mc.ironagearchitecture.roof.RoofCell c=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,pos.up(dy));if(c==null)continue;if(c.designed){for(zone.moddev.mc.ironagearchitecture.roof.RoofMeshes.Face f:zone.moddev.mc.ironagearchitecture.roof.RoofMeshes.get(c,0).faces)if(f.kind==zone.moddev.mc.ironagearchitecture.roof.RoofPart.FASCIA)for(double[] v:f.vertices)board=Math.min(board,v[1]+dy);for(zone.moddev.mc.ironagearchitecture.roof.RoofPart part:c.parts)if(dy==0&&part.kind==zone.moddev.mc.ironagearchitecture.roof.RoofPart.COVER&&part.material>0)for(int i=6;i<part.data.length;i+=8)depth=Math.max(depth,(int)Math.ceil(Math.abs(part.data[i])*(part.material==1?1:.25)));}else if(dy==0)for(int i=6;i<c.skin.length;i+=8)depth=Math.max(depth,(int)Math.ceil(Math.abs(c.skin[i])*(zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cover(block)==1?1:.25)));}
        if(Double.isFinite(board)&&Double.isFinite(edge))depth=Math.max(depth,(int)Math.round((edge-board)*32));return Math.max(0,Math.min(24,depth));
    }
    private static boolean refresh(World w,Node n,boolean checkEntity){
        if(!w.isBlockLoaded(n.pos)||!SnowSurface.candidate(w.getBlockState(n.pos)))return false;
        if(!SnowSurface.available(w,n.pos))return false;
        SnowSurface surface=SnowSurface.at(w,n.pos);
        if(surface.empty()){n.ineligible=true;return false;}
        return refresh(w,n,surface,checkEntity);
    }
    private static boolean refresh(World w,Node n,SnowSurface surface,boolean checkEntity){
        int edges=edges(w,n);if(w.getBlockState(n.pos).getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock&&!SnowSurface.at(w,n.pos.down()).empty())for(EnumFacing f:EnumFacing.HORIZONTALS)if(SnowMesh.edgeHeight(surface,f)<1e-8)edges&=~(1<<f.getHorizontalIndex());int drop=edges==0?0:edgeDrop(w,n.pos,surface),mask=0;for(int dy=-1;dy<=1;dy++)if(permitted(w,n.pos.add(0,dy,0),n.pos)&&SnowMesh.occupies(surface,n.level,dy,edges,drop))mask|=1<<(dy+1);if(checkEntity&&n.level>1)for(int dy=0;dy<=1;dy++){
            if((mask&(1<<(dy+1)))==0)continue;
            BlockPos cell=n.pos.up(dy);
            if(!w.checkNoEntityCollision(new AxisAlignedBB(cell)))
                for(AxisAlignedBB b:SnowMesh.get(surface,n.level,dy,0).boxes)
                    if(!w.checkNoEntityCollision(b.offset(cell)))return false;
        }
        n.surface=surface;n.mask=mask;n.edges=edges;n.drop=drop;return true;
    }
    private static void refreshEdited(Section s,Node n){
        World w=s.world;
        n.dirty=false;
        if(n.level==0)return;
        SnowSurface surface=SnowSurface.candidate(w.getBlockState(n.pos))?SnowSurface.at(w,n.pos):SnowSurface.EMPTY;
        if(surface.empty()){
            n.level=0;
            publish(s,n,true);
            return;
        }
        SnowSurface previous=n.surface;
        int mask=n.mask,edges=n.edges,drop=n.drop;
        if(!refresh(w,n,surface,true)){
            n.dirty=true;
            return;
        }
        if(n.mask!=mask||n.edges!=edges||n.drop!=drop||!previous.equals(n.surface))
            publish(s,n,true);
        else
            helpers(s,n);
    }
private static void assess(Section s,Node n){World w=s.world;if(!w.isBlockLoaded(n.pos))return;long now=w.getTotalWorldTime();if(n.repair){n.repair=false;if(!SnowSurface.candidate(w.getBlockState(n.pos))){remove(w,n.pos);return;}int mask=n.mask;for(int dy=-1;dy<=1;dy++)if(!permitted(w,n.pos.add(0,dy,0),n.pos))n.mask&=~(1<<(dy+1));if(mask!=n.mask)publish(s,n,true);else{boolean blocked=false;for(int dy=-1;dy<=1;dy++){BlockPos p=n.pos.add(0,dy,0);if((n.mask&(1<<(dy+1)))!=0&&w.getBlockState(p).getBlock()==Blocks.AIR&&!w.checkNoEntityCollision(new AxisAlignedBB(p)))for(AxisAlignedBB b:view(w,p).boxes())if(!w.checkNoEntityCollision(b.offset(p)))blocked=true;}if(blocked){n.repair=true;return;}helpers(s,n);}}if(n.dirty){if(!SnowSurface.available(w,n.pos))return;refreshEdited(s,n);}if(n.ineligible)return;if(n.level==0&&!w.isRaining()){n.last=now;return;}if(n.last==0){n.last=now;return;}long elapsed=Math.min(1200,Math.max(0,now-n.last));if(elapsed<20)return;n.last=now;assessments++;
        if(!SnowSurface.candidate(w.getBlockState(n.pos))){remove(w,n.pos);return;}
        if(!ArchitectureConfig.roofSnow){if(n.level>0){n.level=0;publish(s,n,false);}return;}
        BlockPos above=n.pos.up();
        boolean cold=cold(w,above);
        int blockLight=w.getLightFor(EnumSkyBlock.BLOCK,above);
        boolean snow=w.isRaining() && cold && blockLight<10
                && w.provider.canDoRainSnowIce(w.getChunkFromBlockCoords(n.pos)) && exposed(w,n.pos);
        boolean melt=!cold || blockLight>11;
        int limit=snow?(n.level==0?1200:ArchitectureConfig.snowAccumulateSeconds*20):ArchitectureConfig.snowMeltSeconds*20;
        int oldAge=n.age;
        if(snow&&n.level<=ArchitectureConfig.snowMaxLayers||melt&&n.level>0){n.age+=(int)elapsed;if(n.age>=limit){int old=n.level;n.level=melt?(n.level==2?1:n.level-1):n.level+1;boolean ready=n.level==0||refresh(w,n,!melt);if(ready){if(n.level!=1||melt)n.age=0;if(melt)n.meltUntil=now+400;publish(s,n,false);}else{n.level=old;n.age=Math.min(n.age,limit);}}}else n.age=0;
        // The first frost timer is transient. Only already-snowy cells store weather progress.
        if(n.level>0&&n.age!=oldAge){
            s.savedAgesDirty=true;
            w.getChunkFromBlockCoords(n.pos).setChunkModified();
        }
        if(n.level>=5&&ArchitectureConfig.roofSlides&&state(w).nextSlide<=now&&w.rand.nextInt(melt?16384:131072)==0){state(w).nextSlide=now+40;slide(w,n);}
    }
    /** Test/probe entry point uses exactly the production refresh, clearance and publishing path. */
    public static boolean setLevel(World w,BlockPos p,int level){if(w.isRemote||level<0||level>9)return false;Section s=section(w,p);if(s==null)return false;Node n=node(s,p);int old=n.level;n.level=level;if(level!=0&&!refresh(w,n,true)){n.level=old;return false;}n.age=0;n.last=w.getTotalWorldTime();publish(s,n,true);return true;}
    public static boolean meltAvailable(World w){State s=STATES.get(w);return s!=null&&s.latestMeltUntil>w.getTotalWorldTime();}
    public static boolean melting(World w,BlockPos p){for(int y=0;y<=2;y++){Node n=state(w).at(p.up(y));if(n!=null&&n.meltUntil>w.getTotalWorldTime())return true;}return false;}
    public static boolean trySlide(World w,BlockPos pos){Node n=state(w).at(pos);return !w.isRemote&&ArchitectureConfig.roofSlides&&n!=null&&n.level>=5&&slide(w,n);}
    public static boolean canSlide(World w,BlockPos pos){Node n=state(w).at(pos);return !w.isRemote&&n!=null&&n.level>=5&&slide(w,n,true);}
    private static boolean slide(World w,Node n){return slide(w,n,false);}
    private static boolean slide(World w,Node n,boolean preview){
        double area=0,meanHeight=0,nx=0,nz=0;for(double[][] face:n.surface.faces()){double[] normal=SnowMesh.normal(face);if(normal==null)continue;for(int i=1;i+1<face.length;i++){double[] a=face[0],b=face[i],c=face[i+1];double patch=Math.abs((b[0]-a[0])*(c[2]-a[2])-(b[2]-a[2])*(c[0]-a[0]))*.5;area+=patch;meanHeight+=patch*(a[1]+b[1]+c[1])/3;nx+=patch*normal[0];nz+=patch*normal[2];}}
        if(area<1e-8)return false;EnumFacing downhill=null;double best=.01;for(EnumFacing f:EnumFacing.HORIZONTALS){double score=nx*f.getFrontOffsetX()+nz*f.getFrontOffsetZ();if(score>best){best=score;downhill=f;}}
        if(downhill==null)return false;BlockPos at=n.pos,landing=null;int remaining=32;double roofHeight=at.getY()+meanHeight/area;
        route:while(remaining-->0){at=at.offset(downhill);if(!w.isBlockLoaded(at))return false;IBlockState block=w.getBlockState(at);
            if(SnowSurface.candidate(block)){SnowSurface next=SnowSurface.at(w,at);double height=SnowMesh.height(next,.5,.5);if(Double.isNaN(height)||at.getY()+height>roofHeight+.01)return false;roofHeight=at.getY()+height;continue;}
            if(block.getBlock()!=Blocks.AIR&&block.getBlock()!=ArchitectureBlocks.ROOF_SNOW)return false;
            while(remaining-->0&&at.getY()>0){BlockPos belowPos=at.down();if(!w.isBlockLoaded(belowPos))return false;IBlockState below=w.getBlockState(belowPos);
                if(SnowSurface.candidate(below)){SnowSurface next=SnowSurface.at(w,belowPos);double height=SnowMesh.height(next,.5,.5);if(Double.isNaN(height)||belowPos.getY()+height>roofHeight+.01)return false;at=belowPos;roofHeight=at.getY()+height;continue route;}
                if(below.getBlock()==Blocks.SNOW_LAYER){landing=belowPos;break route;}
                if(below.getBlock().isSideSolid(below,w,belowPos,EnumFacing.UP)){landing=at;break route;}
                if(below.getBlock()!=Blocks.AIR&&below.getBlock()!=ArchitectureBlocks.ROOF_SNOW)return false;at=belowPos;
            }return false;
        }
        if(landing==null)return false;IBlockState block=w.getBlockState(landing);int existing=block.getBlock()==Blocks.SNOW_LAYER?block.getValue(BlockSnow.LAYERS):0;if(existing==0&&block.getBlock()!=Blocks.AIR)return false;
        double quantity=volume(n)*8;int layers=(int)Math.floor(quantity+1e-7);if(layers<1||layers+existing>8||!Blocks.SNOW_LAYER.canPlaceBlockAt(w,landing))return false;
        AxisAlignedBB box=new AxisAlignedBB(landing.getX(),landing.getY(),landing.getZ(),landing.getX()+1,landing.getY()+(existing+layers)/8.0,landing.getZ()+1);if(!w.checkNoEntityCollision(box))return false;
        if(preview)return true;
        if(!w.setBlockState(landing,Blocks.SNOW_LAYER.getDefaultState().withProperty(BlockSnow.LAYERS,existing+layers),3))return false;
        n.level=0;n.age=0;publish(section(w,n.pos),n,true);((WorldServer)w).spawnParticle(EnumParticleTypes.SNOW_SHOVEL,n.pos.getX()+.5,n.pos.getY()+.5,n.pos.getZ()+.5,16,.4,.1,.4,.03);((WorldServer)w).spawnParticle(EnumParticleTypes.SNOW_SHOVEL,landing.getX()+.5,landing.getY()+.5,landing.getZ()+.5,12,.4,.1,.4,.03);slides++;return true;
    }
    public static void clearLooseIn(World w,BlockPos p){if(w.isRemote)return;SnowView v=view(w,p);for(SnowView.Piece piece:v.pieces){Node n=state(w).at(piece.owner);if(n!=null&&n.level>0){n.level=0;n.age=0;publish(section(w,n.pos),n,true);}}}
    public static RayTraceResult ray(EntityPlayer player){Vec3d a=SmartThatchBlock.eyes(player);return player.world.rayTraceBlocks(a,a.add(SmartThatchBlock.look(player).scale(6)));}
    public static void clear(EntityPlayerMP player,BlockPos hitPos){World w=player.world;if(!ArchitectureConfig.roofSnow||!w.isBlockLoaded(hitPos)||player.getDistanceSq(hitPos)>64||!w.isBlockModifiable(player,hitPos)||!player.canPlayerEdit(hitPos,EnumFacing.UP,player.getHeldItemMainhand()))return;RayTraceResult hit=ray(player);if(hit==null||hit.typeOfHit!=RayTraceResult.Type.BLOCK||!hitPos.equals(hit.getBlockPos())||hit.subHit!=9001)return;Vec3d a=SmartThatchBlock.eyes(player),b=a.add(SmartThatchBlock.look(player).scale(6));BlockPos owner=view(w,hitPos).owner(hitPos,a,b);if(owner==null||!w.isBlockModifiable(player,owner)||!player.canPlayerEdit(owner,EnumFacing.UP,player.getHeldItemMainhand()))return;Node n=state(w).at(owner);if(n==null||n.level==0)return;if(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(w,hitPos,w.getBlockState(hitPos),player)))return;int level=n.level,balls=(int)Math.floor(volume(n)*8+1e-7);n.level=0;n.age=0;n.last=w.getTotalWorldTime();publish(section(w,owner),n,true);ItemStack tool=player.getHeldItemMainhand();boolean shovel=tool!=null&&tool.getItem().getToolClasses(tool).contains("shovel");if(shovel&&!player.capabilities.isCreativeMode){if(level>1&&balls>0)Block.spawnAsEntity(w,hitPos,new ItemStack(Items.SNOWBALL,balls));tool.damageItem(1,player);}w.playSound(null,hitPos,SoundEvents.BLOCK_SNOW_BREAK,SoundCategory.BLOCKS,.8f,1);}
    private static void step(Section s){World w=s.world;BlockPos corner=s.corner;if(!w.isBlockLoaded(corner)||state(w).chunks.get(s.key)!=s)return;
        if(!s.indexed){Chunk chunk=w.getChunkFromBlockCoords(corner);for(int count=0;count<64&&s.scan<65536;count++,s.scan++){int i=s.scan;if(chunk.getBlockStorageArray()[i>>12]==null){s.scan=(i|4095);continue;}BlockPos p=s.scanAt.setPos(s.x*16+(i&15),i>>8,s.z*16+((i>>4)&15));IBlockState current=chunk.getBlockState(p);if(current.getBlock()==ArchitectureBlocks.ROOF_SNOW){if(!occupied(s,p)){changing++;try{w.setBlockState(p,Blocks.AIR.getDefaultState(),2);}finally{changing--;}}}else if(SnowSurface.candidate(current))node(s,p);}if(s.scan>=65536)s.indexed=true;
        }else if(!s.weatherOrder.isEmpty()){Node n=s.weatherOrder.remove();if(!n.removed){s.weatherOrder.add(n);assess(s,n);}}
        if(!s.indexed||!s.nodes.isEmpty())queue(s);
    }
    private static int renderSections(Node node) {
        int sections = 0;
        for (int dy=-1;dy<=1;dy++) {
            int y = node.pos.getY() + dy;
            if ((node.mask & (1 << (dy+1))) != 0 && y >= 0 && y < 256) sections |= 1 << (y >> 4);
        }
        return sections;
    }

    public static void receive(World w,int x,int z,boolean first,List<Node> nodes) {
        State state = state(w);
        long key = chunkKey(x,z);
        Section chunk = state.chunks.get(key);
        if (chunk == null) {
            if (nodes.isEmpty()) return;
            chunk = new Section(w,x,z);
            state.chunks.put(key,chunk);
        }
        int sections = 0;
        if (first) {
            for (Node previous : chunk.nodes.values()) {
                if (previous.level == 0) continue;
                sections |= renderSections(previous);
                previous.level = 0;
                assemble(w,previous);
            }
            chunk.nodes.clear();
        }
        long now = w.getTotalWorldTime();
        for (Node node : nodes) {
            long pos = node.pos.toLong();
            Node previous = node.level > 0 || node.meltUntil > now
                    ? chunk.nodes.put(pos,node) : chunk.nodes.remove(pos);
            if (previous != null && previous.level > 0) sections |= renderSections(previous);
            if (node.level > 0) sections |= renderSections(node);
            if (previous != null || node.level > 0 || node.meltUntil > now) assemble(w,node);
        }
        if (chunk.nodes.isEmpty()) state.chunks.remove(key);
        while (sections != 0) {
            int y = Integer.numberOfTrailingZeros(sections);
            w.markBlockRangeForRenderUpdate(x*16,y*16,z*16,x*16+15,y*16+15,z*16+15);
            sections &= sections - 1;
        }
    }
    private static NBTTagCompound snapshot(Section s){
        if(s.saved==null){
            s.saved=SnowStorage.write(s.indexed,s.nodes.values());
        }else if(needsSnapshot(s)){
            s.saved=SnowStorage.updateAges(s.saved,s.indexed,s.nodes.values());
        }
        s.savedAgesDirty=false;
        return s.saved;
    }
    private static boolean needsSnapshot(Section section) {
        return section.saved==null || section.savedAgesDirty || section.saved.getBoolean("indexed")!=section.indexed;
    }
    public static final class Events {
        @SubscribeEvent public void load(ChunkDataEvent.Load e){
            if(e.getWorld().isRemote)return;
            Section s=new Section(e.getWorld(),e.getChunk().xPosition,e.getChunk().zPosition);
            NBTTagCompound tag=e.getData().getCompoundTag(TAG);
            SnowStorage.read(tag,s.x,s.z,s.nodes);
            s.indexed=tag.getBoolean("indexed");
            if(tag.getInteger("version")==2)s.saved=tag;
            s.weatherOrder.addAll(s.nodes.values());
            state(e.getWorld()).chunks.put(chunkKey(s.x,s.z),s);
        }
        @SubscribeEvent public void loaded(ChunkEvent.Load e){if(e.getWorld().isRemote)return;RETIRED.remove(e.getChunk());State state=state(e.getWorld());long key=chunkKey(e.getChunk().xPosition,e.getChunk().zPosition);Section s=state.chunks.computeIfAbsent(key,k->new Section(e.getWorld(),e.getChunk().xPosition,e.getChunk().zPosition));queue(s);}
        @SubscribeEvent public void save(ChunkDataEvent.Save e) {
            long started=SaveTiming.start();
            State state=STATES.get(e.getWorld());
            Section section=state==null?null:state.chunks.get(chunkKey(e.getChunk().xPosition,e.getChunk().zPosition));
            boolean rebuilt=started!=0 && section!=null && needsSnapshot(section);
            NBTTagCompound tag=section==null?RETIRED.get(e.getChunk()):snapshot(section);
            if(tag!=null)e.getData().setTag(TAG,tag);
            SaveTiming.finish(SaveTiming.SNOW_CHUNK,started,rebuilt);
        }
        @SubscribeEvent public void unload(ChunkEvent.Unload e){
            State state=STATES.get(e.getWorld());
            if(state==null)return;
            Section c=state.chunks.remove(chunkKey(e.getChunk().xPosition,e.getChunk().zPosition));
            if(c==null)return;
            if(e.getWorld().isRemote){
                for(Node n:c.nodes.values()){n.level=0;assemble(e.getWorld(),n);}
            }else{
                long started=SaveTiming.start();
                boolean rebuilt=started!=0 && needsSnapshot(c);
                RETIRED.put(e.getChunk(),snapshot(c));
                SaveTiming.finish(SaveTiming.SNOW_UNLOAD,started,rebuilt);
                WORK.remove(c);
                SnowNetwork.forget(e.getWorld(),c.x,c.z);
            }
        }
        @SubscribeEvent public void unload(WorldEvent.Unload e){STATES.remove(e.getWorld());if(!e.getWorld().isRemote)WORK.removeIf(s->s.world==e.getWorld());}
        @SubscribeEvent public void tick(TickEvent.ServerTickEvent e){if(e.phase!=TickEvent.Phase.END)return;long start=System.nanoTime(),deadline=start+1000000;int jobs=0;while(!WORK.isEmpty()&&jobs++<1024&&System.nanoTime()<deadline){Section s=WORK.remove();s.queued=false;step(s);}lastWorkNanos=System.nanoTime()-start;maxWorkNanos=Math.max(maxWorkNanos,lastWorkNanos);SnowNetwork.flush();}
        @SubscribeEvent public void changed(BlockEvent.NeighborNotifyEvent e){edited(e.getWorld(),e.getPos());for(EnumFacing f:e.getNotifiedSides())edited(e.getWorld(),e.getPos().offset(f));}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void click(PlayerInteractEvent.LeftClickBlock e){if(!ArchitectureConfig.roofSnow&&!e.getWorld().isRemote)return;RayTraceResult hit=ray(e.getEntityPlayer());if(hit==null||hit.subHit!=9001||!e.getPos().equals(hit.getBlockPos()))return;e.setCanceled(true);if(e.getWorld().isRemote)SnowNetwork.request(e.getPos());else if(e.getEntityPlayer() instanceof EntityPlayerMP)clear((EntityPlayerMP)e.getEntityPlayer(),e.getPos());}
        @SubscribeEvent public void watch(ChunkWatchEvent.Watch e){SnowNetwork.watch(e.getPlayer(),e.getChunk().chunkXPos,e.getChunk().chunkZPos);}
        @SubscribeEvent public void unwatch(ChunkWatchEvent.UnWatch e){SnowNetwork.unwatch(e.getPlayer(),e.getChunk().chunkXPos,e.getChunk().chunkZPos);}
        @SubscribeEvent public void logout(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent e){SnowNetwork.logout(e.player);}
    }
    static Map<Long,Node> chunkNodes(World w,int x,int z) {
        Section section = state(w).chunks.get(chunkKey(x,z));
        return section == null ? Collections.emptyMap() : section.nodes;
    }
    public static Collection<Node> chunk(World w,int x,int z){return chunkNodes(w,x,z).values();}
}
