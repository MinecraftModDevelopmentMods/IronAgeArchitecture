package zone.moddev.mc.ironagearchitecture.roof;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** A snow or lighting edit may save an unchanged roof hundreds of times. Keep its immutable bytes. */
final class RoofChunkStorage {
    static final String LEGACY="ironagearchitecture_roof_cells_v1", PACKED="ironagearchitecture_roof_cells";
    private static final int VERSION=3, MAX_CELLS=65536, MAX_RECORD_BYTES=1024*1024;
    private final Map<Long,RoofCell> cells=new ConcurrentHashMap<>();
    final Map<Long,RoofCell> view=Collections.unmodifiableMap(cells);
    private byte[] snapshot;

    synchronized void put(long pos, RoofCell cell) {
        RoofCell previous=cell==null?cells.remove(pos):cells.put(pos,cell);
        if(!java.util.Objects.equals(previous,cell)) snapshot=null;
    }

    synchronized boolean save(NBTTagCompound tag) {
        boolean rebuilt=false;
        if(cells.isEmpty()) {
            tag.removeTag(PACKED);
        } else {
            rebuilt=prepareSnapshot();
            tag.setByteArray(PACKED,snapshot);
        }
        tag.removeTag(LEGACY);
        return rebuilt;
    }

    synchronized boolean needsSnapshot() {
        return snapshot==null && !cells.isEmpty();
    }

    synchronized boolean prepareSnapshot() {
        if(!needsSnapshot())return false;
        snapshot=encode();
        return true;
    }

    private byte[] encode() {
        if(cells.size()>MAX_CELLS)throw new IllegalStateException("Too many roof cells in chunk");
        ByteBuf bytes=Unpooled.buffer(Math.min(1024*1024,128*cells.size()+5));
        try {
            BlockPos first=BlockPos.fromLong(cells.keySet().iterator().next());
            int chunkX=first.getX()>>4,chunkZ=first.getZ()>>4;
            bytes.writeByte(VERSION);
            bytes.writeInt(cells.size());
            bytes.writeInt(chunkX);
            bytes.writeInt(chunkZ);
            DataOutput out=new ByteBufOutputStream(bytes);
            for(Map.Entry<Long,RoofCell> entry:cells.entrySet()) {
                BlockPos pos=BlockPos.fromLong(entry.getKey());
                if((pos.getX()>>4)!=chunkX||(pos.getZ()>>4)!=chunkZ||pos.getY()<0||pos.getY()>255)
                    throw new IllegalStateException("Roof cell outside saved chunk");
                out.writeShort(pos.getY()<<8 | (pos.getZ()&15)<<4 | (pos.getX()&15));
                writeCell(out,entry.getValue());
            }
            byte[] result=new byte[bytes.writerIndex()];
            bytes.getBytes(0,result);
            return result;
        } catch(IOException error) {
            throw new IllegalStateException("Cannot encode roof chunk",error);
        } finally {
            bytes.release();
        }
    }

    private static void writeCell(DataOutput out, RoofCell cell) throws IOException {
        out.writeLong(cell.plan.getMostSignificantBits());
        out.writeLong(cell.plan.getLeastSignificantBits());
        out.writeLong(cell.owner.toLong());
        out.writeBoolean(cell.designed);
        if(!cell.designed) {
            writeInts(out,cell.timber,512);
            writeInts(out,cell.skin,256);
            return;
        }
        if(cell.parts.size()>48||cell.windows.size()>8)throw new IllegalStateException("Too many parts in roof cell");
        out.writeByte(cell.parts.size());
        for(int i=0;i<cell.parts.size();i++) {
            RoofPart part=cell.parts.get(i);
            if(part.id.length()>100||part.kind<0||part.kind>RoofPart.GUTTER||part.material<0||part.material>255)
                throw new IllegalStateException("Invalid packed roof part");
            out.writeUTF(part.id);
            out.writeLong(part.root.toLong());
            out.writeByte(part.kind);
            out.writeByte(part.material);
            out.writeByte(part.facing.getIndex());
            writeInts(out,part.data,2048);
        }
        out.writeByte(cell.windows.size());
        for(int i=0;i<cell.windows.size();i++) {
            RoofWindow w=cell.windows.get(i);
            if(!validWindow(w.dx,w.dy,w.dz,w.y32,w.slope32,w.style,w.joins,w.rise32)
                    ||w.facing.getHorizontalIndex()<0)throw new IllegalStateException("Invalid packed roof window");
            out.writeUTF(w.id);
            out.writeLong(w.owner.toLong());
            out.writeByte(w.dx); out.writeByte(w.dy); out.writeByte(w.dz);
            out.writeByte(w.y32); out.writeByte(w.slope32); out.writeByte(w.style);
            out.writeByte(w.joins); out.writeByte(w.facing.getHorizontalIndex());
            out.writeByte((w.vertical?1:0)|(w.right?2:0)|(w.open?4:0)|(w.powered?8:0));
            out.writeByte(w.rise32);
        }
    }

    private static void writeInts(DataOutput out, int[] values, int limit) throws IOException {
        if(values.length>limit||values.length%8!=0)throw new IllegalStateException("Invalid packed roof geometry");
        out.writeShort(values.length);
        for(int value:values) out.writeInt(value);
    }

    static RoofChunkStorage load(NBTTagCompound tag, int x, int z) {
        if(!tag.hasKey(PACKED) && !tag.hasKey(LEGACY)) return null;
        if(tag.hasKey(PACKED) && tag.hasKey(LEGACY)) throw new IllegalStateException("Ambiguous roof chunk");
        RoofChunkStorage store=new RoofChunkStorage();
        if(tag.hasKey(PACKED)) {
            if(!tag.hasKey(PACKED,7)) throw new IllegalStateException("Invalid packed roof chunk");
            store.readBytes(tag.getByteArray(PACKED),x,z);
        } else {
            NBTTagList list=tag.getTagList(LEGACY,10);
            if(list.tagCount()>MAX_CELLS) throw new IllegalStateException("Invalid roof chunk");
            for(int i=0;i<list.tagCount();i++) store.readCell(list.getCompoundTagAt(i),x,z);
        }
        return store;
    }

    private void readBytes(byte[] bytes, int x, int z) {
        try {
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));
            int version=in.readUnsignedByte();
            if(version!=2 && version!=VERSION) throw new IllegalStateException("Unknown roof chunk version");
            int count=in.readInt();
            if(count<0||count>MAX_CELLS) throw new IllegalStateException("Invalid packed roof cell count");
            if(version==VERSION && (in.readInt()!=x || in.readInt()!=z))
                throw new IllegalStateException("Packed roof data in wrong chunk");
            for(int i=0;i<count;i++) {
                if(version==2) {
                    int length=in.readInt(),start=bytes.length-in.available();
                    if(length<=0||length>MAX_RECORD_BYTES||length>in.available()) throw new IllegalStateException("Invalid roof cell length");
                    DataInputStream record=new DataInputStream(new ByteArrayInputStream(bytes,start,length));
                    readCell(CompressedStreamTools.read(record,new NBTSizeTracker(MAX_RECORD_BYTES*4L)),x,z);
                    if(record.available()!=0 || in.skipBytes(length)!=length) throw new IllegalStateException("Malformed roof cell");
                } else {
                    int local=in.readUnsignedShort();
                    long pos=new BlockPos((x<<4)+(local&15),local>>>8,(z<<4)+((local>>4)&15)).toLong();
                    insert(pos,readTypedCell(in));
                }
            }
            if(in.available()!=0) throw new IllegalStateException("Trailing roof chunk data");
            if(version==VERSION) snapshot=bytes;
        } catch(IOException error) {
            throw new IllegalStateException("Cannot decode roof chunk",error);
        }
    }

    private static RoofCell readTypedCell(DataInputStream in) throws IOException {
        UUID plan=new UUID(in.readLong(),in.readLong());
        BlockPos owner=BlockPos.fromLong(in.readLong());
        int type=in.readUnsignedByte();
        if(type==0)return new RoofCell(plan,owner,readInts(in,512),readInts(in,256));
        if(type!=1)throw new IllegalStateException("Unknown roof descriptor type");
        int partCount=in.readUnsignedByte();
        if(partCount>48)throw new IllegalStateException("Too many roof parts");
        List<RoofPart> parts=new ArrayList<>(partCount);
        for(int i=0;i<partCount;i++) {
            String id=in.readUTF();
            BlockPos root=BlockPos.fromLong(in.readLong());
            int kind=in.readUnsignedByte(),material=in.readUnsignedByte(),face=in.readUnsignedByte();
            if(id.length()>100||kind>RoofPart.GUTTER||face>5)throw new IllegalStateException("Invalid packed roof part");
            parts.add(new RoofPart(id,root,kind,material,readInts(in,2048),EnumFacing.getFront(face)));
        }
        int windowCount=in.readUnsignedByte();
        if(windowCount>8)throw new IllegalStateException("Too many roof windows");
        List<RoofWindow> windows=windowCount==0?Collections.emptyList():new ArrayList<>(windowCount);
        for(int i=0;i<windowCount;i++) {
            String id=in.readUTF();
            BlockPos root=BlockPos.fromLong(in.readLong());
            int dx=in.readByte(),dy=in.readByte(),dz=in.readByte(),y=in.readByte();
            int slope=in.readUnsignedByte(),style=in.readUnsignedByte(),joins=in.readUnsignedByte();
            int face=in.readUnsignedByte(),flags=in.readUnsignedByte(),rise=in.readUnsignedByte();
            if(!validWindow(dx,dy,dz,y,slope,style,joins,rise)||face>3||flags>15)
                throw new IllegalStateException("Invalid packed roof window");
            windows.add(new RoofWindow(id,root,dx,dy,dz,y,slope,style,joins,EnumFacing.getHorizontal(face),
                    (flags&1)!=0,(flags&2)!=0,(flags&4)!=0,(flags&8)!=0).rise(rise));
        }
        return new RoofCell(plan,owner,parts,windows);
    }

    private static boolean validWindow(int dx,int dy,int dz,int y,int slope,int style,int joins,int rise) {
        return dx>=-4&&dx<=4&&dy>=-6&&dy<=6&&dz>=-4&&dz<=4&&y>=-64&&y<=64&&slope>=0&&slope<=64&&
                style>=0&&style<=23&&joins>=0&&joins<=15&&rise>=0&&rise<=16;
    }

    private static int[] readInts(DataInputStream in, int limit) throws IOException {
        int length=in.readUnsignedShort();
        if(length>limit||length%8!=0||length*4>in.available())throw new IllegalStateException("Invalid packed roof geometry");
        int[] data=new int[length];
        for(int i=0;i<length;i++)data[i]=in.readInt();
        return data;
    }

    private void readCell(NBTTagCompound tag, int x, int z) {
        if(!tag.hasKey("pos",4)||tag.getBoolean("delete")) throw new IllegalStateException("Missing roof descriptor");
        long key=tag.getLong("pos");
        BlockPos pos=BlockPos.fromLong(key);
        if((pos.getX()>>4)!=x||(pos.getZ()>>4)!=z||pos.getY()<0||pos.getY()>255) throw new IllegalStateException("Roof cell in wrong chunk");
        insert(key,RoofCell.read(tag));
    }

    private void insert(long key,RoofCell cell) {
        if(cells.put(key,cell)!=null) throw new IllegalStateException("Duplicate roof cell");
    }
}
