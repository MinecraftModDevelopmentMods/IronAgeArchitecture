package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import io.netty.buffer.*;
import net.minecraft.entity.player.*;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.*;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.relauncher.Side;
import zone.moddev.mc.ironagearchitecture.IronAgeArchitecture;

/** Snow-only deltas, with a per-packet geometry dictionary and coalesced chunk delivery. */
public final class SnowNetwork {
    private static final FMLEventChannel ACTIONS=NetworkRegistry.INSTANCE.newEventDrivenChannel("iaa_snow_clear");
    private static final SimpleNetworkWrapper CHANNEL=NetworkRegistry.INSTANCE.newSimpleChannel("iaa_roof_snow");
    private static final Map<EntityPlayerMP,LinkedHashMap<Long,Pending>> PENDING=new WeakHashMap<>();
    private static final Map<EntityPlayerMP,Long> LAST=new WeakHashMap<>();
    private static final class Pending {boolean first;long due;final LinkedHashMap<Long,SnowRuntime.Node> nodes=new LinkedHashMap<>();}
    public static long encodedBytes,decodedBytes,packets;
    private static int rotation;
    private SnowNetwork(){}
    public static void register(){ACTIONS.register(new ClearHandler());CHANNEL.registerMessage(Handler.class,Snapshot.class,0,Side.CLIENT);}
    public static void request(BlockPos pos){PacketBuffer bytes=new PacketBuffer(Unpooled.buffer(8));bytes.writeLong(pos.toLong());ACTIONS.sendToServer(new FMLProxyPacket(bytes,"iaa_snow_clear"));}
    public static final class ClearHandler {
        @SubscribeEvent public void receive(FMLNetworkEvent.ServerCustomPacketEvent e){FMLProxyPacket packet=e.getPacket();if(!(packet.handler() instanceof net.minecraft.network.NetHandlerPlayServer)||packet.payload().readableBytes()!=8)return;EntityPlayerMP player=((net.minecraft.network.NetHandlerPlayServer)packet.handler()).playerEntity;BlockPos p=BlockPos.fromLong(packet.payload().getLong(packet.payload().readerIndex()));player.getServerWorld().addScheduledTask(()->{long now=player.world.getTotalWorldTime();if(LAST.getOrDefault(player,Long.MIN_VALUE/2)+2>now)return;LAST.put(player,now);SnowRuntime.clear(player,p);});}
    }
    private static SnowRuntime.Node copy(SnowRuntime.Node n){SnowRuntime.Node c=new SnowRuntime.Node(n.pos);c.level=n.level;c.mask=n.mask;c.edges=n.edges;c.drop=n.drop;c.surface=n.level==0?SnowSurface.EMPTY:n.surface;c.meltUntil=n.meltUntil;return c;}
    private static Pending pending(EntityPlayerMP p,int x,int z){return PENDING.computeIfAbsent(p,k->new LinkedHashMap<>()).computeIfAbsent(SnowRuntime.chunkKey(x,z),k->new Pending());}
    public static void dirty(World w,SnowRuntime.Node n,boolean immediate){if(w.isRemote)return;for(EntityPlayer player:w.playerEntities)if(player instanceof EntityPlayerMP){EntityPlayerMP p=(EntityPlayerMP)player;int x=n.pos.getX()>>4,z=n.pos.getZ()>>4;if(!((WorldServer)w).getPlayerChunkMap().isPlayerWatchingChunk(p,x,z))continue;Pending a=pending(p,x,z);if(a.nodes.isEmpty())a.due=w.getTotalWorldTime()+20;if(immediate)a.due=0;a.nodes.put(n.pos.toLong(),copy(n));}}
    public static void watch(EntityPlayerMP p,int x,int z){Pending a=pending(p,x,z);a.first=true;a.due=0;a.nodes.clear();for(SnowRuntime.Node n:SnowRuntime.chunk(p.world,x,z))if(n.level>0)a.nodes.put(n.pos.toLong(),copy(n));}
    public static void unwatch(EntityPlayerMP p,int x,int z){Map<Long,Pending> a=PENDING.get(p);if(a!=null)a.remove(SnowRuntime.chunkKey(x,z));}
    public static void logout(EntityPlayer p){PENDING.remove(p);LAST.remove(p);}
    public static void forget(World w,int x,int z){for(EntityPlayerMP p:new ArrayList<>(PENDING.keySet()))if(p.world==w)unwatch(p,x,z);}
    /** Together with the desk's 224 KiB / 1.5 ms allocation this preserves the existing total network budget. */
    public static void flush(){long end=System.nanoTime()+500000;int bytes=0;if(PENDING.isEmpty())return;List<EntityPlayerMP> players=new ArrayList<>(PENDING.keySet());Collections.rotate(players,-(rotation++%players.size()));for(EntityPlayerMP p:players){if(p.connection==null){logout(p);continue;}LinkedHashMap<Long,Pending> chunks=PENDING.get(p);Iterator<Map.Entry<Long,Pending>> it=chunks.entrySet().iterator();while(it.hasNext()&&bytes<32768&&System.nanoTime()<end){Map.Entry<Long,Pending> e=it.next();int x=(int)(e.getKey()>>32),z=(int)(long)e.getKey();Pending a=e.getValue();if(!((WorldServer)p.world).getPlayerChunkMap().isPlayerWatchingChunk(p,x,z)){it.remove();continue;}if(a.due>p.world.getTotalWorldTime())continue;Snapshot packet=new Snapshot();packet.dimension=p.dimension;packet.x=x;packet.z=z;packet.first=a.first;int size=24;Set<SnowSurface> shapes=new HashSet<>();Iterator<SnowRuntime.Node> cells=a.nodes.values().iterator();while(cells.hasNext()&&packet.nodes.size()<32){SnowRuntime.Node n=cells.next();int extra=24+(shapes.contains(n.surface)?0:2+n.surface.packed().length);if(!packet.nodes.isEmpty()&&size+extra>16384)break;packet.nodes.add(n);shapes.add(n.surface);size+=extra;cells.remove();}CHANNEL.sendTo(packet,p);bytes+=size;packets++;a.first=false;if(a.nodes.isEmpty())it.remove();}if(chunks.isEmpty())PENDING.remove(p);if(System.nanoTime()>=end||bytes>=32768)break;}}
    public static final class Snapshot implements IMessage {
        public int dimension,x,z;public boolean first;public final List<SnowRuntime.Node> nodes=new ArrayList<>();
        @Override public void toBytes(ByteBuf b){int start=b.writerIndex();b.writeInt(dimension);b.writeInt(x);b.writeInt(z);b.writeBoolean(first);List<SnowSurface> surfaces=new ArrayList<>();for(SnowRuntime.Node n:nodes)if(!surfaces.contains(n.surface))surfaces.add(n.surface);b.writeByte(surfaces.size());for(SnowSurface surface:surfaces){int[] data=surface.packed();b.writeShort(data.length);for(int v:data)b.writeByte(v);}b.writeByte(nodes.size());for(SnowRuntime.Node n:nodes){b.writeLong(n.pos.toLong());b.writeByte(n.level);b.writeByte(n.mask);b.writeByte(n.edges);b.writeByte(n.drop);b.writeByte(surfaces.indexOf(n.surface));b.writeLong(n.meltUntil);}encodedBytes+=b.writerIndex()-start;}
        @Override public void fromBytes(ByteBuf b){int start=b.readerIndex();dimension=b.readInt();x=b.readInt();z=b.readInt();first=b.readBoolean();int count=b.readUnsignedByte();if(count>32)throw new IllegalArgumentException("Too many snow surfaces");List<SnowSurface> surfaces=new ArrayList<>();int total=0;for(int i=0;i<count;i++){int length=b.readUnsignedShort();if(length>4096||(total+=length)>16384)throw new IllegalArgumentException("Snow snapshot too large");int[] data=new int[length];for(int j=0;j<length;j++)data[j]=b.readUnsignedByte();surfaces.add(new SnowSurface(data));}int cells=b.readUnsignedByte();if(cells>32)throw new IllegalArgumentException("Too many snow cells");for(int i=0;i<cells;i++){SnowRuntime.Node n=new SnowRuntime.Node(BlockPos.fromLong(b.readLong()));n.level=b.readUnsignedByte();n.mask=b.readUnsignedByte();n.edges=b.readUnsignedByte();n.drop=b.readUnsignedByte();int index=b.readUnsignedByte();if(index>=surfaces.size()||n.level>9||n.mask>7||n.edges>15||n.drop>24||n.pos.getY()<0||n.pos.getY()>255||(n.pos.getX()>>4)!=x||(n.pos.getZ()>>4)!=z)throw new IllegalArgumentException("Invalid snow snapshot");n.surface=surfaces.get(index);n.meltUntil=b.readLong();nodes.add(n);}decodedBytes+=b.readerIndex()-start;}
    }
    public static final class Handler implements IMessageHandler<Snapshot,IMessage>{public IMessage onMessage(Snapshot packet,MessageContext context){IronAgeArchitecture.proxy.snowSnapshot(packet);return null;}}
}
