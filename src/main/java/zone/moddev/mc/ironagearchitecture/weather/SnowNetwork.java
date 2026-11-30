package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import io.netty.buffer.*;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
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
    private static FMLEventChannel ACTIONS;
    private static SimpleNetworkWrapper CHANNEL;
    private static final Map<EntityPlayerMP,Map<Long,Pending>> PENDING=new WeakHashMap<>();
    private static final Map<EntityPlayerMP,Long> LAST=new WeakHashMap<>();
    // One bit per outstanding position. Slots are allocated only for occupied 16-high sections.
    static final class Pending {
        boolean first;
        long due;
        int count;
        private int occupiedSections;
        private BitSet[] sections;

        void add(BlockPos pos) {
            int section = pos.getY() >> 4;
            int local = ((pos.getY() & 15) << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15);
            if (sections == null) sections = new BitSet[16];
            BitSet cells = sections[section];
            if (cells == null) {
                sections[section] = cells = new BitSet(local + 1);
                occupiedSections |= 1 << section;
            }
            if (!cells.get(local)) {
                cells.set(local);
                count++;
            }
        }

        int next() {
            int section = Integer.numberOfTrailingZeros(occupiedSections);
            return (section << 12) | sections[section].nextSetBit(0);
        }

        void remove(int local) {
            int section = local >> 12;
            BitSet cells = sections[section];
            cells.clear(local & 4095);
            count--;
            if (cells.isEmpty()) {
                sections[section] = null;
                occupiedSections &= ~(1 << section);
            }
        }
    }
    public static long encodedBytes,decodedBytes,packets;
    private static int rotation;
    private SnowNetwork(){}
    public static void register(){
        ACTIONS=NetworkRegistry.INSTANCE.newEventDrivenChannel("iaa_snow_clear");
        CHANNEL=NetworkRegistry.INSTANCE.newSimpleChannel("iaa_roof_snow");
        ACTIONS.register(new ClearHandler());
        CHANNEL.registerMessage(Handler.class,Snapshot.class,0,Side.CLIENT);
    }
    public static void request(BlockPos pos){PacketBuffer bytes=new PacketBuffer(Unpooled.buffer(8));bytes.writeLong(pos.toLong());ACTIONS.sendToServer(new FMLProxyPacket(bytes,"iaa_snow_clear"));}
    public static final class ClearHandler {
        @SubscribeEvent public void receive(FMLNetworkEvent.ServerCustomPacketEvent e){FMLProxyPacket packet=e.getPacket();if(!(packet.handler() instanceof net.minecraft.network.NetHandlerPlayServer)||packet.payload().readableBytes()!=8)return;EntityPlayerMP player=((net.minecraft.network.NetHandlerPlayServer)packet.handler()).playerEntity;BlockPos p=BlockPos.fromLong(packet.payload().getLong(packet.payload().readerIndex()));player.getServerWorld().addScheduledTask(()->{long now=player.world.getTotalWorldTime();if(LAST.getOrDefault(player,Long.MIN_VALUE/2)+2>now)return;LAST.put(player,now);SnowRuntime.clear(player,p);});}
    }
    static Map<Long,Pending> pendingChunks(EntityPlayerMP player) {
        // Preserve watch order while hashing both coordinates of the packed chunk key.
        return PENDING.computeIfAbsent(player,k -> new Long2ObjectLinkedOpenHashMap<>());
    }

    private static Pending pending(EntityPlayerMP player,int x,int z) {
        return pendingChunks(player).computeIfAbsent(SnowRuntime.chunkKey(x,z),k -> new Pending());
    }

    public static void dirty(World world,SnowRuntime.Node node,boolean immediate) {
        if (world.isRemote) return;
        int x = node.pos.getX() >> 4, z = node.pos.getZ() >> 4;
        for (EntityPlayer player : world.playerEntities) {
            if (!(player instanceof EntityPlayerMP)) continue;
            EntityPlayerMP watcher = (EntityPlayerMP)player;
            if (!((WorldServer)world).getPlayerChunkMap().isPlayerWatchingChunk(watcher,x,z)) continue;
            Pending pending = pending(watcher,x,z);
            if (!pending.first && pending.count == 0) pending.due = world.getTotalWorldTime() + 20;
            if (immediate) pending.due = 0;
            pending.add(node.pos);
        }
    }

    public static void watch(EntityPlayerMP player,int x,int z) {
        Pending snapshot = new Pending();
        snapshot.first = true;
        for (SnowRuntime.Node node : SnowRuntime.chunk(player.world,x,z)) {
            if (node.level > 0) snapshot.add(node.pos);
        }
        pendingChunks(player).put(SnowRuntime.chunkKey(x,z),snapshot);
    }

    public static void unwatch(EntityPlayerMP player,int x,int z) {
        Map<Long,Pending> chunks = PENDING.get(player);
        if (chunks != null) chunks.remove(SnowRuntime.chunkKey(x,z));
    }

    public static void logout(EntityPlayer player) { PENDING.remove(player); LAST.remove(player); }

    public static void forget(World world,int x,int z) {
        if (world.isRemote) return;
        long chunk = SnowRuntime.chunkKey(x,z);
        for (Map.Entry<EntityPlayerMP,Map<Long,Pending>> entry : PENDING.entrySet()) {
            if (entry.getKey().world == world) entry.getValue().remove(chunk);
        }
    }

    /** Together with the desk's 224 KiB / 1.5 ms allocation this preserves the existing total network budget. */
    public static void flush() {
        if (PENDING.isEmpty()) return;
        long deadline = System.nanoTime() + 500000;
        int bytes = 0;
        List<EntityPlayerMP> players = new ArrayList<>(PENDING.keySet());
        Collections.rotate(players,-Math.floorMod(rotation++,players.size()));
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (EntityPlayerMP player : players) {
            if (player.connection == null) { logout(player); continue; }
            Map<Long,Pending> chunks = PENDING.get(player);
            Iterator<Map.Entry<Long,Pending>> it = chunks.entrySet().iterator();
            while (it.hasNext() && bytes < 32768 && System.nanoTime() < deadline) {
                Map.Entry<Long,Pending> entry = it.next();
                int x = (int)(entry.getKey() >> 32), z = (int)(long)entry.getKey();
                if (!((WorldServer)player.world).getPlayerChunkMap().isPlayerWatchingChunk(player,x,z)) {
                    it.remove();
                    continue;
                }
                Pending pending = entry.getValue();
                if (pending.due > player.world.getTotalWorldTime()) continue;
                Snapshot packet = new Snapshot(player.dimension,x,z,pending.first,Math.min(32,pending.count));
                Map<Long,SnowRuntime.Node> current = SnowRuntime.chunkNodes(player.world,x,z);
                while (pending.count > 0 && packet.count < 32) {
                    int local = pending.next();
                    long key = cursor.setPos(x * 16 + (local & 15),local >> 8,z * 16 + ((local >> 4) & 15)).toLong();
                    if (!packet.append(key,current.get(key))) break;
                    pending.remove(local);
                }
                CHANNEL.sendTo(packet,player);
                bytes += packet.bytes;
                packets++;
                pending.first = false;
                if (pending.count == 0) it.remove();
            }
            if (chunks.isEmpty()) PENDING.remove(player);
            if (bytes >= 32768 || System.nanoTime() >= deadline) break;
        }
    }

    public static final class Snapshot implements IMessage {
        public int dimension,x,z;
        public boolean first;
        public final List<SnowRuntime.Node> nodes = new ArrayList<>();

        // Seal just the fields which cross the wire before handing a packet to Netty.
        private long[] positions,melting;
        private int[] states;
        private List<SnowSurface> dictionary;
        private int count,bytes = 15;

        public Snapshot() { }
        Snapshot(int dimension,int x,int z,boolean first,int capacity) {
            this.dimension=dimension;
            this.x=x;
            this.z=z;
            this.first=first;
            positions = new long[capacity];
            melting = new long[capacity];
            states = new int[capacity];
            dictionary = new ArrayList<>();
        }

        boolean append(long position,SnowRuntime.Node node) {
            if (count == positions.length) return false;
            SnowSurface surface = node == null || node.level == 0 ? SnowSurface.EMPTY : node.surface;
            int shape = dictionary.indexOf(surface);
            int cost = 21 + (shape < 0 ? 2 + surface.packedLength() : 0);
            if (bytes + cost > 16384) return false;
            if (shape < 0) {
                shape = dictionary.size();
                dictionary.add(surface);
            }
            positions[count] = position;
            if (node != null) {
                states[count] = node.level | (node.mask << 4) | (node.edges << 7) | (node.drop << 11);
                melting[count] = node.meltUntil;
            }
            states[count++] |= shape << 16;
            bytes += cost;
            return true;
        }

        @Override public void toBytes(ByteBuf buffer) {
            if (dictionary == null) {
                Snapshot outbound = new Snapshot(dimension,x,z,first,Math.min(32,nodes.size()));
                for (SnowRuntime.Node node : nodes) {
                    if (!outbound.append(node.pos.toLong(),node)) throw new IllegalArgumentException("Snow snapshot too large");
                }
                outbound.toBytes(buffer);
                return;
            }
            int start = buffer.writerIndex();
            buffer.writeInt(dimension);
            buffer.writeInt(x);
            buffer.writeInt(z);
            buffer.writeBoolean(first);
            buffer.writeByte(dictionary.size());
            for (SnowSurface surface : dictionary) {
                buffer.writeShort(surface.packedLength());
                surface.writePacked(buffer);
            }
            buffer.writeByte(count);
            for (int i=0;i<count;i++) {
                int value = states[i];
                buffer.writeLong(positions[i]);
                buffer.writeByte(value & 15);
                buffer.writeByte((value >> 4) & 7);
                buffer.writeByte((value >> 7) & 15);
                buffer.writeByte((value >> 11) & 31);
                buffer.writeByte(value >> 16);
                buffer.writeLong(melting[i]);
            }
            encodedBytes += buffer.writerIndex() - start;
        }
        @Override public void fromBytes(ByteBuf b){int start=b.readerIndex();dimension=b.readInt();x=b.readInt();z=b.readInt();first=b.readBoolean();int count=b.readUnsignedByte();if(count>32)throw new IllegalArgumentException("Too many snow surfaces");List<SnowSurface> surfaces=new ArrayList<>();int total=0;for(int i=0;i<count;i++){int length=b.readUnsignedShort();if(length>4096||(total+=length)>16384)throw new IllegalArgumentException("Snow snapshot too large");int[] data=new int[length];for(int j=0;j<length;j++)data[j]=b.readUnsignedByte();surfaces.add(SnowSurface.shared(data));}int cells=b.readUnsignedByte();if(cells>32)throw new IllegalArgumentException("Too many snow cells");for(int i=0;i<cells;i++){SnowRuntime.Node n=new SnowRuntime.Node(BlockPos.fromLong(b.readLong()));n.level=b.readUnsignedByte();n.mask=b.readUnsignedByte();n.edges=b.readUnsignedByte();n.drop=b.readUnsignedByte();int index=b.readUnsignedByte();if(index>=surfaces.size()||n.level>9||n.mask>7||n.edges>15||n.drop>24||n.pos.getY()<0||n.pos.getY()>255||(n.pos.getX()>>4)!=x||(n.pos.getZ()>>4)!=z)throw new IllegalArgumentException("Invalid snow snapshot");n.surface=surfaces.get(index);n.meltUntil=b.readLong();nodes.add(n);}decodedBytes+=b.readerIndex()-start;}
    }
    public static final class Handler implements IMessageHandler<Snapshot,IMessage>{public IMessage onMessage(Snapshot packet,MessageContext context){IronAgeArchitecture.proxy.snowSnapshot(packet);return null;}}
}
