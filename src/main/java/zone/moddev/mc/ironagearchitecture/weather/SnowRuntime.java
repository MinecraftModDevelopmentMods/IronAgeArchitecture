package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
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
        public final BlockPos pos;public int level,mask,edges,age,drop;public boolean dirty,ineligible,repair;public long last,meltUntil;public SnowSurface surface=SnowSurface.EMPTY;
        public Node(BlockPos p){pos=p.toImmutable();}
        public NBTTagCompound write(){NBTTagCompound n=new NBTTagCompound();n.setLong("pos",pos.toLong());n.setByte("level",(byte)level);n.setByte("mask",(byte)mask);n.setByte("edges",(byte)edges);n.setByte("drop",(byte)drop);n.setInteger("age",age);n.setIntArray("surface",surface.packed());return n;}
        public static Node read(NBTTagCompound n){Node a=new Node(BlockPos.fromLong(n.getLong("pos")));a.level=n.getByte("level");a.mask=n.getByte("mask");a.edges=n.getByte("edges");a.drop=n.getByte("drop");a.age=n.getInteger("age");if(a.pos.getY()<0||a.pos.getY()>255||a.level<0||a.level>9||a.mask<0||a.mask>7||a.edges<0||a.edges>15||a.drop<0||a.drop>24||a.age<0||a.age>2400000)throw new IllegalArgumentException("Invalid roof snow state");a.surface=new SnowSurface(n.getIntArray("surface"));return a;}
    }
    public static final class State {
        public final Map<Long,Section> chunks=new LinkedHashMap<>();
        public long latestMeltUntil,nextSlide;
        public final Map<Long,SnowView> views=new ConcurrentHashMap<>();
        public Node at(BlockPos p){Section c=chunks.get(chunkKey(p.getX()>>4,p.getZ()>>4));return c==null?null:c.nodes.get(p.toLong());}
    }
    private static final class Section {
        final World world;final int x,z;final BlockPos corner;final BlockPos.MutableBlockPos scanAt=new BlockPos.MutableBlockPos();final LinkedHashMap<Long,Node> nodes=new LinkedHashMap<>();
        final ArrayDeque<Long> weatherOrder=new ArrayDeque<>();final Set<Long> weatherKeys=new HashSet<>();int scan;boolean indexed,queued;
        Section(World w,int x,int z){world=w;this.x=x;this.z=z;corner=new BlockPos(x*16,64,z*16);}
    }
    private SnowRuntime(){}
    public static State state(World w){return STATES.computeIfAbsent(w,k->new State());}
    public static long chunkKey(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    private static Section section(World w,BlockPos p){return state(w).chunks.get(chunkKey(p.getX()>>4,p.getZ()>>4));}
    public static SnowView view(World w,BlockPos p){if(w==null)return SnowView.EMPTY;State s=STATES.get(w);return s==null?SnowView.EMPTY:s.views.getOrDefault(p.toLong(),SnowView.EMPTY);}
    private static Node node(Section s,BlockPos pos){long key=pos.toLong();Node n=s.nodes.get(key);if(n==null){n=new Node(pos);s.nodes.put(key,n);}if(s.weatherKeys.add(key))s.weatherOrder.add(key);return n;}
    private static void queue(Section s){if(!s.queued&&!s.world.isRemote){s.queued=true;WORK.add(s);}}
    public static void edited(World w,BlockPos pos){if(w.isRemote||changing>0)return;Section s=section(w,pos);if(s==null)return;if(w.isBlockLoaded(pos)&&SnowSurface.candidate(w.getBlockState(pos))&&!s.nodes.containsKey(pos.toLong())){node(s,pos);}Node n=s.nodes.get(pos.toLong());if(n!=null){n.dirty=true;n.ineligible=false;if(n.level>0&&SnowSurface.available(w,pos)&&!SnowSurface.at(w,pos).equals(n.surface)){n.level=0;n.age=0;n.last=w.getTotalWorldTime();publish(s,n,true);}}queue(s);}
    public static void remove(World w,BlockPos p){if(w.isRemote||changing>0)return;Section s=section(w,p);if(s==null)return;Node n=s.nodes.remove(p.toLong());if(n!=null){n.level=0;publish(s,n,true);}}
    public static void obstructed(World w,BlockPos p){if(w.isRemote||changing>0)return;for(SnowView.Piece piece:view(w,p).pieces){Node n=state(w).at(piece.owner);if(n!=null){n.level=0;n.age=0;publish(section(w,n.pos),n,true);}}}
    public static double volume(Node n){double v=0;for(int dy=0;dy<=1;dy++)if((n.mask&(1<<(dy+1)))!=0)v+=SnowMesh.get(n.surface,n.level,dy,0).volume();return Math.min(1,v);}
    private static boolean permitted(World w,BlockPos p,BlockPos owner){
        if(p.getY()<0||p.getY()>255||!w.isBlockLoaded(p))return false;IBlockState state=w.getBlockState(p);
        if(state.getBlock()==Blocks.AIR||state.getBlock()==ArchitectureBlocks.ROOF_SNOW||p.equals(owner))return true;
        if(state.getBlock() instanceof SmartThatchBlock&&((SmartThatchBlock)state.getBlock()).helper)return owner.equals(SmartThatchBlock.parent(w,p));
        if(state.getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock){zone.moddev.mc.ironagearchitecture.roof.RoofCell c=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,p),own=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,owner);return c!=null&&own!=null&&c.plan.equals(own.plan)&&c.windows.isEmpty();}
        return false;
    }
    private static void assemble(World w,Node n){State s=state(w);s.latestMeltUntil=Math.max(s.latestMeltUntil,n.meltUntil);for(int dy=-1;dy<=1;dy++){BlockPos p=n.pos.add(0,dy,0);SnowView old=s.views.getOrDefault(p.toLong(),SnowView.EMPTY);List<SnowView.Piece> parts=new ArrayList<>();for(SnowView.Piece piece:old.pieces)if(!piece.owner.equals(n.pos))parts.add(piece);if(n.level>0&&(n.mask&(1<<(dy+1)))!=0){parts.add(new SnowView.Piece(n.pos,n.surface,n.level,dy,n.edges,n.drop));}if(parts.isEmpty())s.views.remove(p.toLong());else s.views.put(p.toLong(),new SnowView(parts));}}
    private static void helpers(World w,Node n){changing++;try{for(int dy=-1;dy<=1;dy++){BlockPos p=n.pos.add(0,dy,0);if(!w.isBlockLoaded(p)||p.getY()<0||p.getY()>255)continue;IBlockState block=w.getBlockState(p);boolean occupied=state(w).views.containsKey(p.toLong());if(occupied&&block.getBlock()==Blocks.AIR)w.setBlockState(p,ArchitectureBlocks.ROOF_SNOW.getDefaultState(),2);else if(!occupied&&block.getBlock()==ArchitectureBlocks.ROOF_SNOW)w.setBlockState(p,Blocks.AIR.getDefaultState(),2);}}finally{changing--;}}
    private static void publish(Section s,Node n,boolean immediate){assemble(s.world,n);helpers(s.world,n);if(s.world.isBlockLoaded(n.pos))s.world.getChunkFromBlockCoords(n.pos).setChunkModified();SnowNetwork.dirty(s.world,n,immediate);transitions++;}
    private static boolean exposed(World w,Node n){
        BlockPos top=w.getPrecipitationHeight(n.pos);if(top.getY()>n.pos.getY()+8)return false;
        zone.moddev.mc.ironagearchitecture.roof.RoofCell own=w.getBlockState(n.pos).getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock?zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,n.pos):null;
        for(int y=n.pos.getY()+1;y<top.getY();y++){BlockPos at=new BlockPos(n.pos.getX(),y,n.pos.getZ());IBlockState block=w.getBlockState(at);if(block.getBlock()==Blocks.AIR||block.getBlock()==ArchitectureBlocks.ROOF_SNOW)continue;if(own!=null&&block.getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock){zone.moddev.mc.ironagearchitecture.roof.RoofCell above=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,at);if(above!=null&&own.plan.equals(above.plan))continue;}return false;}return true;
    }
    public static boolean cold(World w,BlockPos p){return w.canSnowAt(p,false);}
    private static int edges(World w,Node n){if(!ArchitectureConfig.roofIcicles)return 0;int mask=0;for(EnumFacing f:EnumFacing.HORIZONTALS){BlockPos next=n.pos.offset(f);if(w.isBlockLoaded(next)&&w.isAirBlock(next)&&w.isAirBlock(next.down()))mask|=1<<f.getHorizontalIndex();}return mask;}
    private static int edgeDrop(World w,BlockPos pos){
        IBlockState block=w.getBlockState(pos);if(SmartThatchBlock.owner(block))return 16;if(block.getBlock() instanceof FasciaBlock)return 6;
        if(!(block.getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock))return 0;
        int depth=0;double board=Double.POSITIVE_INFINITY,edge=Double.POSITIVE_INFINITY;SnowSurface surface=SnowSurface.at(w,pos);for(EnumFacing side:EnumFacing.HORIZONTALS){double h=SnowMesh.edgeHeight(surface,side);if(!Double.isNaN(h))edge=Math.min(edge,h);}
        for(int dy=0;dy>=-1;dy--){zone.moddev.mc.ironagearchitecture.roof.RoofCell c=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cell(w,pos.up(dy));if(c==null)continue;if(c.designed){for(zone.moddev.mc.ironagearchitecture.roof.RoofMeshes.Face f:zone.moddev.mc.ironagearchitecture.roof.RoofMeshes.get(c,0).faces)if(f.kind==zone.moddev.mc.ironagearchitecture.roof.RoofPart.FASCIA)for(double[] v:f.vertices)board=Math.min(board,v[1]+dy);for(zone.moddev.mc.ironagearchitecture.roof.RoofPart part:c.parts)if(dy==0&&part.kind==zone.moddev.mc.ironagearchitecture.roof.RoofPart.COVER&&part.material>0)for(int i=6;i<part.data.length;i+=8)depth=Math.max(depth,(int)Math.ceil(Math.abs(part.data[i])*(part.material==1?1:.25)));}else if(dy==0)for(int i=6;i<c.skin.length;i+=8)depth=Math.max(depth,(int)Math.ceil(Math.abs(c.skin[i])*(zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cover(block)==1?1:.25)));}
        if(Double.isFinite(board)&&Double.isFinite(edge))depth=Math.max(depth,(int)Math.round((edge-board)*32));return Math.max(0,Math.min(24,depth));
    }
    private static boolean refresh(World w,Node n,boolean checkEntity){
        if(!w.isBlockLoaded(n.pos)||!SnowSurface.candidate(w.getBlockState(n.pos)))return false;
        if(!SnowSurface.available(w,n.pos))return false;SnowSurface surface=SnowSurface.at(w,n.pos);if(surface.empty()){n.ineligible=true;return false;}
        int edges=edges(w,n);if(w.getBlockState(n.pos).getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock&&!SnowSurface.at(w,n.pos.down()).empty())for(EnumFacing f:EnumFacing.HORIZONTALS)if(SnowMesh.edgeHeight(surface,f)<1e-8)edges&=~(1<<f.getHorizontalIndex());int drop=edges==0?0:edgeDrop(w,n.pos),mask=0;for(int dy=-1;dy<=1;dy++)if(permitted(w,n.pos.add(0,dy,0),n.pos)&&SnowMesh.occupies(surface,n.level,dy,edges,drop))mask|=1<<(dy+1);if(checkEntity)for(int dy=0;dy<=1;dy++)if((mask&(1<<(dy+1)))!=0)for(AxisAlignedBB b:SnowMesh.get(surface,n.level,dy,0).boxes)if(!w.checkNoEntityCollision(b.offset(n.pos.add(0,dy,0))))return false;
        n.surface=surface;n.mask=mask;n.edges=edges;n.drop=drop;return true;
    }
    private static void assess(Section s,Node n){World w=s.world;if(!w.isBlockLoaded(n.pos))return;long now=w.getTotalWorldTime();if(n.repair){n.repair=false;if(!SnowSurface.candidate(w.getBlockState(n.pos))){remove(w,n.pos);return;}int mask=n.mask;for(int dy=-1;dy<=1;dy++)if(!permitted(w,n.pos.add(0,dy,0),n.pos))n.mask&=~(1<<(dy+1));if(mask!=n.mask)publish(s,n,true);else{boolean blocked=false;for(int dy=-1;dy<=1;dy++){BlockPos p=n.pos.add(0,dy,0);if((n.mask&(1<<(dy+1)))!=0&&w.getBlockState(p).getBlock()==Blocks.AIR)for(AxisAlignedBB b:view(w,p).boxes())if(!w.checkNoEntityCollision(b.offset(p)))blocked=true;}if(blocked){n.repair=true;return;}helpers(w,n);}}if(n.dirty){if(!SnowSurface.available(w,n.pos))return;n.dirty=false;if(n.level>0){if(!SnowSurface.candidate(w.getBlockState(n.pos))||SnowSurface.at(w,n.pos).empty()){n.level=0;publish(s,n,true);}else if(refresh(w,n,true))publish(s,n,true);else n.dirty=true;}}if(n.ineligible)return;if(n.level==0&&!w.isRaining()){n.last=now;return;}if(n.last==0){n.last=now;return;}long elapsed=Math.min(1200,Math.max(0,now-n.last));if(elapsed<20)return;n.last=now;assessments++;
        if(!SnowSurface.candidate(w.getBlockState(n.pos))){remove(w,n.pos);return;}
        if(!ArchitectureConfig.roofSnow){if(n.level>0){n.level=0;publish(s,n,false);}return;}
        boolean cold=cold(w,n.pos.up()),lit=w.getLightFor(EnumSkyBlock.BLOCK,n.pos.up())>11;
        boolean snow=w.isRaining()&&cold&&!lit&&w.provider.canDoRainSnowIce(w.getChunkFromBlockCoords(n.pos))&&exposed(w,n)&&w.getLightFor(EnumSkyBlock.BLOCK,n.pos.up())<10;
        boolean melt=!cold||lit;int limit=snow?(n.level==0?1200:ArchitectureConfig.snowAccumulateSeconds*20):ArchitectureConfig.snowMeltSeconds*20;
        int oldAge=n.age;
        if(snow&&n.level<=ArchitectureConfig.snowMaxLayers||melt&&n.level>0){n.age+=(int)elapsed;if(n.age>=limit){int old=n.level;n.level=melt?(n.level==2?1:n.level-1):n.level+1;boolean ready=n.level==0||refresh(w,n,!melt);if(ready){if(n.level!=1||melt)n.age=0;if(melt)n.meltUntil=now+400;publish(s,n,false);}else{n.level=old;n.age=Math.min(n.age,limit);}}}else n.age=0;
        if(n.age!=oldAge)w.getChunkFromBlockCoords(n.pos).setChunkModified();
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
    private static void step(Section s){World w=s.world;BlockPos corner=s.corner;if(!w.isBlockLoaded(corner)||section(w,corner)!=s)return;
        if(!s.indexed){Chunk chunk=w.getChunkFromBlockCoords(corner);for(int count=0;count<64&&s.scan<65536;count++,s.scan++){int i=s.scan;if(chunk.getBlockStorageArray()[i>>12]==null){s.scan=(i|4095);continue;}BlockPos p=s.scanAt.setPos(s.x*16+(i&15),i>>8,s.z*16+((i>>4)&15));IBlockState current=chunk.getBlockState(p);if(current.getBlock()==ArchitectureBlocks.ROOF_SNOW){if(!state(w).views.containsKey(p.toLong())){changing++;try{w.setBlockState(p,Blocks.AIR.getDefaultState(),2);}finally{changing--;}}}else if(SnowSurface.candidate(current))node(s,p);}if(s.scan>=65536)s.indexed=true;
        }else if(!s.weatherOrder.isEmpty()){Long key=s.weatherOrder.remove();Node n=s.nodes.get(key);if(n==null)s.weatherKeys.remove(key);else{s.weatherOrder.add(key);assess(s,n);}}
        if(!s.indexed||!s.nodes.isEmpty())queue(s);
    }
    public static void receive(World w,int x,int z,boolean first,List<Node> nodes){State s=state(w);long key=chunkKey(x,z);Section chunk=s.chunks.computeIfAbsent(key,k->new Section(w,x,z));if(first){for(Node n:chunk.nodes.values()){n.level=0;assemble(w,n);}chunk.nodes.clear();}for(Node n:nodes){chunk.nodes.put(n.pos.toLong(),n);assemble(w,n);}Set<Integer> sections=new HashSet<>();for(Node n:nodes)for(int dy=-1;dy<=1;dy++)if(n.pos.getY()+dy>=0&&n.pos.getY()+dy<=255)sections.add((n.pos.getY()+dy)>>4);for(int y:sections)w.markBlockRangeForRenderUpdate(x*16,y*16,z*16,x*16+15,y*16+15,z*16+15);}
    private static NBTTagCompound snapshot(Section s){NBTTagCompound tag=new NBTTagCompound();tag.setInteger("version",1);tag.setBoolean("indexed",s.indexed);int[] index=new int[s.nodes.size()];int at=0;NBTTagList snow=new NBTTagList();for(Node n:s.nodes.values()){index[at++]=(n.pos.getX()&15)|((n.pos.getZ()&15)<<4)|(n.pos.getY()<<8);if(n.level>0)snow.appendTag(n.write());}tag.setIntArray("index",index);tag.setTag("snow",snow);return tag;}
    public static final class Events {
        @SubscribeEvent public void load(ChunkDataEvent.Load e){if(e.getWorld().isRemote)return;Section s=new Section(e.getWorld(),e.getChunk().xPosition,e.getChunk().zPosition);NBTTagCompound tag=e.getData().getCompoundTag(TAG);if(tag.hasKey("version")&&tag.getInteger("version")!=1)throw new IllegalStateException("Unsupported roof snow version");int[] index=tag.getIntArray("index");if(index.length>65536)throw new IllegalStateException("Roof snow index too large");for(int local:index){if(local<0||local>65535)throw new IllegalStateException("Invalid roof snow index");BlockPos p=new BlockPos(s.x*16+(local&15),(local>>8)&255,s.z*16+((local>>4)&15));long pos=p.toLong();if((p.getX()>>4)!=s.x||(p.getZ()>>4)!=s.z||p.getY()<0||p.getY()>255)throw new IllegalStateException("Roof snow index in wrong chunk");s.nodes.put(pos,new Node(p));}s.indexed=tag.getBoolean("indexed");NBTTagList list=tag.getTagList("snow",10);if(list.tagCount()>65536)throw new IllegalStateException("Roof snow chunk too large");for(int i=0;i<list.tagCount();i++){Node n=Node.read(list.getCompoundTagAt(i));n.repair=true;if((n.pos.getX()>>4)!=s.x||(n.pos.getZ()>>4)!=s.z)throw new IllegalStateException("Roof snow in wrong chunk");s.nodes.put(n.pos.toLong(),n);}s.weatherKeys.addAll(s.nodes.keySet());s.weatherOrder.addAll(s.nodes.keySet());state(e.getWorld()).chunks.put(chunkKey(s.x,s.z),s);for(Node n:s.nodes.values())if(n.level>0)assemble(e.getWorld(),n);}
        @SubscribeEvent public void loaded(ChunkEvent.Load e){if(e.getWorld().isRemote)return;RETIRED.remove(e.getChunk());State state=state(e.getWorld());long key=chunkKey(e.getChunk().xPosition,e.getChunk().zPosition);Section s=state.chunks.computeIfAbsent(key,k->new Section(e.getWorld(),e.getChunk().xPosition,e.getChunk().zPosition));queue(s);}
        @SubscribeEvent public void save(ChunkDataEvent.Save e){State state=STATES.get(e.getWorld());Section s=state==null?null:state.chunks.get(chunkKey(e.getChunk().xPosition,e.getChunk().zPosition));NBTTagCompound tag=s==null?RETIRED.get(e.getChunk()):snapshot(s);if(tag!=null)e.getData().setTag(TAG,tag);}
        @SubscribeEvent public void unload(ChunkEvent.Unload e){State s=STATES.get(e.getWorld());if(s==null)return;Section c=s.chunks.remove(chunkKey(e.getChunk().xPosition,e.getChunk().zPosition));if(c!=null){if(!e.getWorld().isRemote)RETIRED.put(e.getChunk(),snapshot(c));for(Node n:c.nodes.values()){int level=n.level;try{n.level=0;assemble(e.getWorld(),n);}finally{n.level=level;}}WORK.remove(c);SnowNetwork.forget(e.getWorld(),c.x,c.z);}}
        @SubscribeEvent public void unload(WorldEvent.Unload e){STATES.remove(e.getWorld());WORK.removeIf(s->s.world==e.getWorld());}
        @SubscribeEvent public void tick(TickEvent.ServerTickEvent e){if(e.phase!=TickEvent.Phase.END)return;long start=System.nanoTime(),deadline=start+1000000;int jobs=0;while(!WORK.isEmpty()&&jobs++<1024&&System.nanoTime()<deadline){Section s=WORK.remove();s.queued=false;step(s);}lastWorkNanos=System.nanoTime()-start;maxWorkNanos=Math.max(maxWorkNanos,lastWorkNanos);SnowNetwork.flush();}
        @SubscribeEvent public void changed(BlockEvent.NeighborNotifyEvent e){edited(e.getWorld(),e.getPos());for(EnumFacing f:e.getNotifiedSides())edited(e.getWorld(),e.getPos().offset(f));}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void click(PlayerInteractEvent.LeftClickBlock e){if(!ArchitectureConfig.roofSnow&&!e.getWorld().isRemote)return;RayTraceResult hit=ray(e.getEntityPlayer());if(hit==null||hit.subHit!=9001||!e.getPos().equals(hit.getBlockPos()))return;e.setCanceled(true);if(e.getWorld().isRemote)SnowNetwork.request(e.getPos());else if(e.getEntityPlayer() instanceof EntityPlayerMP)clear((EntityPlayerMP)e.getEntityPlayer(),e.getPos());}
        @SubscribeEvent public void watch(ChunkWatchEvent.Watch e){SnowNetwork.watch(e.getPlayer(),e.getChunk().chunkXPos,e.getChunk().chunkZPos);}
        @SubscribeEvent public void unwatch(ChunkWatchEvent.UnWatch e){SnowNetwork.unwatch(e.getPlayer(),e.getChunk().chunkXPos,e.getChunk().chunkZPos);}
        @SubscribeEvent public void logout(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent e){SnowNetwork.logout(e.player);}
    }
    public static Collection<Node> chunk(World w,int x,int z){Section s=state(w).chunks.get(chunkKey(x,z));return s==null?Collections.emptyList():s.nodes.values();}
}
