package zone.moddev.mc.ironagearchitecture.weather;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.Node;

/** Chunk-local snow. All arrays attached to the saved tag belong to that snapshot. */
final class SnowStorage {
    private static final int CHUNK_VOLUME=65536;

    private SnowStorage(){}

    static NBTTagCompound write(boolean indexed,Collection<Node> nodes){
        int[] index=new int[nodes.size()];
        int ordinal=0,wet=0,paletteBytes=0;
        Map<SnowSurface,Integer> palette=new LinkedHashMap<>();
        for(Node node:nodes){
            BlockPos p=node.pos;
            index[ordinal++]=(p.getX()&15)|((p.getZ()&15)<<4)|(p.getY()<<8);
            if(node.level==0)continue;
            wet++;
            if(!palette.containsKey(node.surface)){
                palette.put(node.surface,palette.size());
                paletteBytes+=2+node.surface.packedLength();
            }
        }
        // One palette per chunk. Lengths use two bytes; all coordinates are in 0..32.
        byte[] shapes=new byte[paletteBytes];
        int at=0;
        for(SnowSurface surface:palette.keySet()){
            int length=surface.packedLength();
            shapes[at++]=(byte)(length>>>8);
            shapes[at++]=(byte)length;
            surface.copyTo(shapes,at);
            at+=length;
        }
        // Records follow the index order so the reader creates each live node just once.
        int[] records=new int[wet*3];
        at=0;ordinal=0;
        for(Node node:nodes){
            if(node.level>0){
                records[at++]=ordinal|(node.level<<16)|(node.mask<<20)|(node.edges<<23)|(node.drop<<27);
                records[at++]=node.age;
                records[at++]=palette.get(node.surface);
            }
            ordinal++;
        }
        return tag(indexed,index,shapes,records);
    }

    /** Layout and palette are immutable once queued for Anvil I/O. Only the record ages need copying. */
    static NBTTagCompound updateAges(NBTTagCompound previous, boolean indexed, Collection<Node> nodes) {
        int[] records=previous.getIntArray("records").clone();
        int ordinal=0,record=0;
        for(Node node:nodes){
            if(record>=records.length)break;
            if((records[record]&65535)==ordinal){
                records[record+1]=node.age;
                record+=3;
            }
            ordinal++;
        }
        return tag(indexed,previous.getIntArray("index"),previous.getByteArray("shapes"),records);
    }

    private static NBTTagCompound tag(boolean indexed,int[] index,byte[] shapes,int[] records) {
        NBTTagCompound tag=new NBTTagCompound();
        tag.setInteger("version",2);
        tag.setBoolean("indexed",indexed);
        tag.setIntArray("index",index);
        tag.setByteArray("shapes",shapes);
        tag.setIntArray("records",records);
        return tag;
    }

    static void read(NBTTagCompound tag,int x,int z,Map<Long,Node> nodes){
        int version=tag.hasKey("version")?tag.getInteger("version"):1;
        if(version!=1&&version!=2)throw new IllegalStateException("Unsupported roof snow version "+version);
        int[] index=tag.getIntArray("index");
        if(index.length>CHUNK_VOLUME)throw new IllegalArgumentException("Roof snow index too large");
        int[] records=version==2?tag.getIntArray("records"):new int[0];
        if(records.length%3!=0||records.length/3>index.length)throw new IllegalArgumentException("Invalid roof snow records");
        List<SnowSurface> shapes=decodePalette(tag.getByteArray("shapes"),records.length/3);
        int at=0;
        for(int i=0;i<index.length;i++){
            int local=index[i];
            if(local<0||local>=CHUNK_VOLUME)throw new IllegalArgumentException("Invalid roof snow index");
            Node node=new Node(new BlockPos(x*16+(local&15),local>>>8,z*16+((local>>>4)&15)));
            if(at<records.length&&(records[at]&65535)==i){
                int header=records[at++];
                node.level=(header>>>16)&15;
                node.mask=(header>>>20)&7;
                node.edges=(header>>>23)&15;
                node.drop=header>>>27;
                node.age=records[at++];
                int shape=records[at++];
                if(node.level<1||node.level>9||node.drop>24||node.age<0||node.age>2400000||shape<0||shape>=shapes.size())
                    throw new IllegalArgumentException("Invalid roof snow state");
                node.surface=shapes.get(shape);
                node.repair=true;
            }
            if(nodes.put(node.pos.toLong(),node)!=null)throw new IllegalArgumentException("Duplicate roof snow position");
        }
        if(at!=records.length)throw new IllegalArgumentException("Invalid roof snow record index");
        if(version==1){
            NBTTagList legacy=tag.getTagList("snow",10);
            if(legacy.tagCount()>CHUNK_VOLUME)throw new IllegalArgumentException("Roof snow chunk too large");
            for(int i=0;i<legacy.tagCount();i++){
                Node node=Node.read(legacy.getCompoundTagAt(i));
                if((node.pos.getX()>>4)!=x||(node.pos.getZ()>>4)!=z)throw new IllegalArgumentException("Roof snow in wrong chunk");
                node.repair=true;
                nodes.put(node.pos.toLong(),node);
            }
        }
    }

    private static List<SnowSurface> decodePalette(byte[] bytes,int maxShapes){
        List<SnowSurface> shapes=new ArrayList<>();
        for(int at=0;at<bytes.length;){
            if(bytes.length-at<2||shapes.size()>=maxShapes)throw new IllegalArgumentException("Invalid roof snow palette");
            int length=((bytes[at++]&255)<<8)|(bytes[at++]&255);
            if(length==0||length>4096||length>bytes.length-at)throw new IllegalArgumentException("Invalid roof snow surface length");
            int[] coordinates=new int[length];
            for(int i=0;i<length;i++)coordinates[i]=bytes[at++]&255;
            shapes.add(SnowSurface.shared(coordinates));
        }
        return shapes;
    }
}
