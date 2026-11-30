package zone.moddev.mc.ironagearchitecture.probe;

import java.util.*;
import java.security.MessageDigest;
import java.lang.reflect.Field;
import java.util.concurrent.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import zone.moddev.mc.ironagearchitecture.block.*;
import zone.moddev.mc.ironagearchitecture.SmartCobNetwork;
import zone.moddev.mc.ironagearchitecture.roof.RoofNetwork;
import zone.moddev.mc.ironagearchitecture.weather.SnowNetwork;
import zone.moddev.mc.ironagearchitecture.weather.SnowRuntime;

/** Snapshot ordinary roof states and saved wall descriptors; hashing never reads a world. */
final class MPFingerprint {
    static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"MP verification hashes");t.setDaemon(true);return t;});
    static final class Snapshot {final SortedMap<Long,Integer> roof=new TreeMap<>();final SortedMap<Long,SmartCobProfile> cob=new TreeMap<>();final SortedMap<Long,Integer> timber=new TreeMap<>();final SortedMap<Long,int[]> frames=new TreeMap<>(),snow=new TreeMap<>();}
    static Snapshot capture(World world,int x,int z){Snapshot s=new Snapshot();for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){int cx=x+dx,cz=z+dz;if(!world.isBlockLoaded(new BlockPos(cx*16,64,cz*16)))continue;Chunk chunk=world.getChunkFromChunkCoords(cx,cz);for(ExtendedBlockStorage section:chunk.getBlockStorageArray())if(section!=null&&!section.isEmpty())for(int px=0;px<16;px++)for(int py=0;py<16;py++)for(int pz=0;pz<16;pz++){IBlockState state=section.get(px,py,pz);if(state.getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock||state.getBlock() instanceof zone.moddev.mc.ironagearchitecture.roof.RoofWindowBlock){BlockPos p=new BlockPos(cx*16+px,section.getYLocation()+py,cz*16+pz);zone.moddev.mc.ironagearchitecture.roof.RoofCell c=zone.moddev.mc.ironagearchitecture.roof.RoofData.get(world).at(world,p);if(c==null)s.frames.put(p.toLong(),new int[]{-1});else if(c.designed)s.frames.put(p.toLong(),frameCode(state.getBlock().getRegistryName()+"#"+state.getBlock().getMetaFromState(state)+"|"+c.write().toString()));else{int[] values=new int[c.timber.length+c.skin.length+3];values[0]=state.getValue(zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.WOOD);values[1]=zone.moddev.mc.ironagearchitecture.roof.RoofFrameBlock.cover(state);values[2]=c.timber.length;System.arraycopy(c.timber,0,values,3,c.timber.length);System.arraycopy(c.skin,0,values,3+c.timber.length,c.skin.length);s.frames.put(p.toLong(),values);}}else if(SmartThatchBlock.owner(state)){BlockPos p=new BlockPos(cx*16+px,section.getYLocation()+py,cz*16+pz);s.roof.put(p.toLong(),ThatchShape.at(world,p,state).code);}else if(SmartThatchBlock.active(state)){BlockPos p=new BlockPos(cx*16+px,section.getYLocation()+py,cz*16+pz),above=SmartThatchBlock.parent(world,p);s.roof.put(p.toLong(),above==null?-1:65536+ThatchShape.at(world,above,world.getBlockState(above)).code);}}for(zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.Node n:zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.chunk(world,cx,cz))if(n.level>0){int[] surface=n.surface.packed(),values=new int[surface.length+4];values[0]=n.level;values[1]=n.mask;values[2]=n.edges;values[3]=n.drop;System.arraycopy(surface,0,values,4,surface.length);s.snow.put(n.pos.toLong(),values);}s.cob.putAll(SmartCobData.get(world).chunk(cx,cz));s.timber.putAll(SmartWallData.get(world).chunk(cx,cz));}return s;}
    // Keep exact content comparison without retaining the full NBT text as four-byte chars.
    private static final ThreadLocal<MessageDigest> FRAME_DIGEST=ThreadLocal.withInitial(()->{try{return MessageDigest.getInstance("SHA-256");}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}});
    private static int[] frameCode(String descriptor){byte[] digest=FRAME_DIGEST.get().digest(descriptor.getBytes(java.nio.charset.StandardCharsets.UTF_8));int[] out=new int[digest.length];for(int i=0;i<digest.length;i++)out[i]=digest[i]&255;return out;}
    static final class Result {final String hash;final int roof,cob,timber;Result(String h,Snapshot s){hash=h;roof=s.roof.size();cob=s.cob.size();timber=s.timber.size();}}
    static boolean snowPending(net.minecraft.entity.player.EntityPlayerMP player){try{java.lang.reflect.Field field=zone.moddev.mc.ironagearchitecture.weather.SnowNetwork.class.getDeclaredField("PENDING");field.setAccessible(true);Map<?,?> all=(Map<?,?>)field.get(null);Map<?,?> pending=(Map<?,?>)all.get(player);return pending!=null&&!pending.isEmpty();}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
    static boolean cobRetrying(World world){try{java.lang.reflect.Field field=SmartCobEvents.class.getDeclaredField("RETRIES");field.setAccessible(true);Map<?,?> all=(Map<?,?>)field.get(null);Map<?,?> pending=(Map<?,?>)all.get(world);return pending!=null&&!pending.isEmpty();}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
    private static Field field(Class<?> type,String name) throws ReflectiveOperationException {
        Field field=type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
    private static Object entry(Class<?> type,String name,Object key) throws ReflectiveOperationException {
        return ((Map<?,?>)field(type,name).get(null)).get(key);
    }
    private static int size(Object queue) {
        if(queue==null)return 0;
        return queue instanceof Map?((Map<?,?>)queue).size():((Collection<?>)queue).size();
    }
    static Map<String,Object> worldQueues(World world) throws ReflectiveOperationException {
        Map<String,Object> report=new LinkedHashMap<>();
        report.put("chunkWork",size(entry(SmartChunkWork.class,"QUEUED",world)));
        for(Class<?> type:Arrays.asList(SmartCobEvents.class,SmartWallEvents.class)){
            Map<String,Object> shape=new LinkedHashMap<>();
            for(String name:Arrays.asList("CHANGES","DIRTY","DEFERRED"))shape.put(name,size(entry(type,name,world)));
            Object active=entry(type,"ACTIVE",world);
            shape.put("active",active!=null);
            if(active!=null){
                shape.put("stale",field(active.getClass(),"stale").getBoolean(active));
                shape.put("resultReady",((Future<?>)field(active.getClass(),"result").get(active)).isDone());
            }
            report.put(type.getSimpleName(),shape);
        }
        Map<?,?> retries=(Map<?,?>)entry(SmartCobEvents.class,"RETRIES",world);
        report.put("cobRetries",size(retries));
        if(retries!=null&&!retries.isEmpty()){
            Map.Entry<?,?> first=retries.entrySet().iterator().next();
            report.put("sampleCobRetry",first.getKey()+" due tick "+first.getValue());
        }
        report.put("thatchPending",SmartThatchEvents.pending(world));
        report.put("thatchRetrying",SmartThatchEvents.retrying(world));
        report.put("weatherSectionsAllWorlds",size(field(SnowRuntime.class,"WORK").get(null)));
        report.put("snowTransitions",SnowRuntime.transitions);
        report.put("snowPackets",SnowNetwork.packets);
        report.put("snowEncodedBytes",SnowNetwork.encodedBytes);
        return report;
    }
    static Map<String,Object> playerQueues(EntityPlayerMP player) throws ReflectiveOperationException {
        Map<String,Object> report=new LinkedHashMap<>();
        report.put("cobNetworkChunks",size(entry(SmartCobNetwork.class,"QUEUED",player)));
        report.put("roofDirtyChunks",size(entry(RoofNetwork.class,"DIRTY",player)));
        report.put("roofOutgoingPackets",size(entry(RoofNetwork.class,"OUT",player)));
        if(player.connection!=null){
            io.netty.channel.Channel channel=player.connection.netManager.channel();
            report.put("channelActive",channel.isActive());
            report.put("channelWritable",channel.isWritable());
            io.netty.channel.ChannelOutboundBuffer buffer=channel.unsafe().outboundBuffer();
            if(buffer!=null)report.put("channelPendingBytes",buffer.totalPendingWriteBytes());
        }
        Map<?,?> snow=(Map<?,?>)entry(SnowNetwork.class,"PENDING",player);
        report.put("snowChunks",size(snow));
        if(snow==null||snow.isEmpty())return report;
        Class<?> type=snow.values().iterator().next().getClass();
        Field first=field(type,"first"), count=field(type,"count"), due=field(type,"due");
        int firstChunks=0,firstPositions=0,liveChunks=0,livePositions=0,immediateChunks=0,immediatePositions=0;
        int waitingChunks=0,unwatched=0,maxCount=0,overdueChunks=0,overduePositions=0,undatedChunks=0;
        long maxOverdueTicks=0,oldestDue=Long.MAX_VALUE;
        long now=player.world.getTotalWorldTime();
        List<String> head=new ArrayList<>();
        for(Map.Entry<?,?> e:snow.entrySet()){
            long key=(Long)e.getKey();int x=(int)(key>>32),z=(int)key;
            Object value=e.getValue();
            int n=count.getInt(value);long deadline=due.getLong(value);
            boolean reset=first.getBoolean(value);
            if(reset){firstChunks++;firstPositions+=n;}
            else if(deadline>0){liveChunks++;livePositions+=n;}
            else{immediateChunks++;immediatePositions+=n;}
            if(deadline>now)waitingChunks++;
            if(deadline>0)oldestDue=Math.min(oldestDue,deadline);
            if(deadline==0)undatedChunks++;
            else if(now>deadline){
                overdueChunks++;
                overduePositions+=n;
                maxOverdueTicks=Math.max(maxOverdueTicks,now-deadline);
            }
            if(!player.getServerWorld().getPlayerChunkMap().isPlayerWatchingChunk(player,x,z))unwatched++;
            maxCount=Math.max(maxCount,n);
            if(head.size()<3)head.add(x+","+z+" first="+reset+" positions="+n+" due="+deadline);
        }
        report.put("snowAwaitingFirstPacketChunks",firstChunks);
        report.put("snowAwaitingFirstPacketPositions",firstPositions);
        report.put("snowBatchedLiveChunks",liveChunks);
        report.put("snowBatchedLivePositions",livePositions);
        // After the first packet, a watch continuation and an immediate edit share this representation.
        report.put("snowContinuationOrImmediateChunks",immediateChunks);
        report.put("snowContinuationOrImmediatePositions",immediatePositions);
        report.put("snowNotDueYetChunks",waitingChunks);
        report.put("snowOverdueDatedChunks",overdueChunks);
        report.put("snowOverdueDatedPositions",overduePositions);
        report.put("snowMaxTicksPastDue",maxOverdueTicks);
        // A dated batch gets its deadline 20 ticks after the first edit. Immediate batches have no timestamp.
        report.put("snowUndatedChunks",undatedChunks);
        if(oldestDue!=Long.MAX_VALUE){
            report.put("snowOldestDatedBatchTicksSinceFirstEdit",Math.max(0,now-oldestDue+20));
        }
        report.put("snowUnwatchedChunks",unwatched);
        report.put("snowLargestChunkPositions",maxCount);
        report.put("snowQueueHead",head);
        return report;
    }
    static void dump(java.nio.file.Path path,Snapshot snapshot){WORKER.submit(()->{Map<String,Object> data=new LinkedHashMap<>();data.put("roof",snapshot.roof);Map<Long,int[]> cob=new TreeMap<>();for(Map.Entry<Long,SmartCobProfile> e:snapshot.cob.entrySet())cob.put(e.getKey(),e.getValue().encode());data.put("cob",cob);data.put("timber",snapshot.timber);data.put("frames",snapshot.frames);data.put("snow",snapshot.snow);MPFiles.write(path,data);});}
    static Future<Result> submit(Snapshot snapshot){return WORKER.submit(()->hash(snapshot));}
    private static void number(MessageDigest digest,long n){for(int i=7;i>=0;i--)digest.update((byte)(n>>>(i*8)));}
    private static Result hash(Snapshot s)throws Exception{MessageDigest digest=MessageDigest.getInstance("SHA-256");number(digest,s.roof.size());for(Map.Entry<Long,Integer> e:s.roof.entrySet()){number(digest,e.getKey());number(digest,e.getValue());}number(digest,s.cob.size());for(Map.Entry<Long,SmartCobProfile> e:s.cob.entrySet()){number(digest,e.getKey());int[] v=e.getValue().encode();number(digest,v.length);for(int n:v)number(digest,n);}number(digest,s.timber.size());for(Map.Entry<Long,Integer> e:s.timber.entrySet()){number(digest,e.getKey());number(digest,e.getValue());}number(digest,s.frames.size());for(Map.Entry<Long,int[]> e:s.frames.entrySet()){number(digest,e.getKey());number(digest,e.getValue().length);for(int v:e.getValue())number(digest,v);}number(digest,s.snow.size());for(Map.Entry<Long,int[]> e:s.snow.entrySet()){number(digest,e.getKey());number(digest,e.getValue().length);for(int v:e.getValue())number(digest,v);}StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format("%02x",b&255));return new Result(hex.toString(),s);}
}
