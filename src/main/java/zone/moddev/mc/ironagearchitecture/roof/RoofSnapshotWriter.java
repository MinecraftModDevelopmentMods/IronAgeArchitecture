package zone.moddev.mc.ironagearchitecture.roof;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.handler.codec.EncoderException;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Map;

/** Stream the existing named NBT packet directly, avoiding a temporary object tree per watcher. */
final class RoofSnapshotWriter {
    private static final int END=0, BYTE=1, INT=3, LONG=4, STRING=8, LIST=9, COMPOUND=10, INTS=11;

    static void write(ByteBuf buffer, Map<Long,RoofCell> cells) {
        // Forge starts this packet in an unpooled heap buffer. Growing it with ensureWritable
        // rounds the conservative scheduler estimate up to the next power of two per watcher.
        int end=buffer.writerIndex()+encodedSize(cells);
        if (end>buffer.capacity()) buffer.capacity(end);
        DataOutput out=new ByteBufOutputStream(buffer);
        try {
            tag(out,COMPOUND,"");
            compounds(out,"cells",cells.size());
            for (Map.Entry<Long,RoofCell> entry:cells.entrySet()) {
                cell(out,entry.getKey(),entry.getValue());
            }
            out.writeByte(END);
        } catch (IOException error) {
            throw new EncoderException(error);
        }
    }

    static int encodedSize(Map<Long,RoofCell> cells) {
        int bytes=17; // root compound, cells list header, compound end
        for (RoofCell cell:cells.values()) {
            if (cell==null) {
                bytes+=25; // delete, pos, end
            } else if (!cell.designed) {
                bytes+=94+4*(cell.timber.length+cell.skin.length);
            } else {
                bytes+=112; // plan, owner, version, both list headers, pos, end
                for (int i=0;i<cell.parts.size();i++) {
                    RoofPart part=cell.parts.get(i);
                    bytes+=70+utfBytes(part.id)+4*part.data.length;
                }
                for (int i=0;i<cell.windows.size();i++) {
                    bytes+=91+utfBytes(cell.windows.get(i).id);
                }
            }
        }
        return bytes;
    }

    // DataOutput.writeUTF uses modified UTF-8, including two bytes for NUL and six for a surrogate pair.
    private static int utfBytes(String s) {
        int bytes=s.length();
        for (int i=0;i<s.length();i++) {
            char c=s.charAt(i);
            if (c==0 || c>127) bytes+=c>2047?2:1;
        }
        return bytes;
    }

    private static void cell(DataOutput out, long pos, RoofCell cell) throws IOException {
        if (cell==null) {
            tag(out,BYTE,"delete");
            out.writeByte(1);
        } else {
            number(out,"planMost",cell.plan.getMostSignificantBits());
            number(out,"planLeast",cell.plan.getLeastSignificantBits());
            number(out,"owner",cell.owner.toLong());
            if (cell.designed) writeDesign(out,cell);
            else {
                ints(out,"timber",cell.timber);
                ints(out,"skin",cell.skin);
            }
        }
        number(out,"pos",pos);
        out.writeByte(END);
    }

    private static void writeDesign(DataOutput out, RoofCell cell) throws IOException {
        integer(out,"version",2);
        compounds(out,"parts",cell.parts.size());
        for (int i=0;i<cell.parts.size();i++) {
            RoofPart part=cell.parts.get(i);
            tag(out,STRING,"id");
            out.writeUTF(part.id);
            number(out,"root",part.root.toLong());
            integer(out,"kind",part.kind);
            integer(out,"material",part.material);
            ints(out,"data",part.data);
            tag(out,BYTE,"facing");
            out.writeByte(part.facing.getIndex());
            out.writeByte(END);
        }
        compounds(out,"windows",cell.windows.size());
        for (int i=0;i<cell.windows.size();i++) {
            RoofWindow w=cell.windows.get(i);
            tag(out,STRING,"id");
            out.writeUTF(w.id);
            number(out,"owner",w.owner.toLong());
            integer(out,"rise",w.rise32);
            tag(out,INTS,"w");
            out.writeInt(12);
            out.writeInt(w.dx); out.writeInt(w.dy); out.writeInt(w.dz);
            out.writeInt(w.y32); out.writeInt(w.slope32); out.writeInt(w.style);
            out.writeInt(w.joins); out.writeInt(w.facing.getHorizontalIndex());
            out.writeInt(w.vertical?1:0); out.writeInt(w.right?1:0);
            out.writeInt(w.open?1:0); out.writeInt(w.powered?1:0);
            out.writeByte(END);
        }
    }

    private static void tag(DataOutput out, int type, String name) throws IOException {
        out.writeByte(type);
        out.writeUTF(name);
    }
    private static void compounds(DataOutput out, String name, int size) throws IOException {
        tag(out,LIST,name);
        out.writeByte(size==0?END:COMPOUND);
        out.writeInt(size);
    }
    private static void integer(DataOutput out, String name, int n) throws IOException {
        tag(out,INT,name);
        out.writeInt(n);
    }
    private static void number(DataOutput out, String name, long n) throws IOException {
        tag(out,LONG,name);
        out.writeLong(n);
    }
    private static void ints(DataOutput out, String name, int[] values) throws IOException {
        tag(out,INTS,name);
        out.writeInt(values.length);
        for (int value:values) out.writeInt(value);
    }
}
